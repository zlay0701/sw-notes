package com.zlay.sw.notes.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zlay.sw.notes.dto.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 登录/注册/微信登录限流：同 IP 每分钟最多 10 次（规格书 6.3）。
 * 采用进程内滑动窗口，最简单且不引入 Redis；多副本部署时需换成共享限流器。
 */
public class AuthRateLimiter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS = 10;
    private static final long WINDOW_MS = 60_000L;
    private static final List<String> LIMITED_PATHS = List.of(
        "/api/auth/register", "/api/auth/login", "/api/auth/wechat"
    );

    private final Map<String, Deque<Long>> requestsByIp = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    /**
     * 构造限流器。
     *
     * @param objectMapper 错误响应序列化器
     */
    public AuthRateLimiter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!LIMITED_PATHS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String ip = request.getRemoteAddr();
        long now = System.currentTimeMillis();
        boolean allowed = allow(ip, now);
        if (!allowed) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getOutputStream().write(
                objectMapper.writeValueAsBytes(new ApiError("RATE_LIMITED", "请求过于频繁，请稍后再试"))
            );
            response.getOutputStream().flush();
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** 在 60 秒窗口内计数；单个 IP 的记录互斥访问，避免并发超限。 */
    private boolean allow(String ip, long now) {
        // 长期运行会累积已过期的 IP 记录，超过 1000 条时顺带清理，避免内存缓慢增长
        if (requestsByIp.size() > 1000) {
            requestsByIp.entrySet().removeIf(entry -> {
                synchronized (entry.getValue()) {
                    return entry.getValue().isEmpty() || now - entry.getValue().peekLast() >= WINDOW_MS;
                }
            });
        }
        Deque<Long> timestamps = requestsByIp.computeIfAbsent(ip, key -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_REQUESTS) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }
}
