package com.zlay.sw.notes.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zlay.sw.notes.dto.ApiError;
import com.zlay.sw.notes.exception.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * JWT 鉴权过滤器：除白名单接口外，全部要求 Authorization: Bearer <accessToken>。
 * 认证成功后把 userId 写入 SecurityContext，控制器通过 CurrentUser 注解或工具类读取。
 */
public class AuthFilter extends OncePerRequestFilter {

    /** 免鉴权路径；本地签名图片下载地址虽免 JWT，但服务端会验签并校验附件归属。 */
    private static final List<String> PUBLIC_PREFIXES = List.of(
        "/api/health",
        "/api/auth/register",
        "/api/auth/login",
        "/api/auth/wechat",
        "/api/auth/refresh",
        "/api/attachments/local"
    );

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    /**
     * 构造过滤器。
     *
     * @param jwtService JWT 校验服务
     * @param objectMapper 错误响应序列化器
     */
    public AuthFilter(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || isPublic(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeUnauthorized(response);
            return;
        }

        try {
            long userId = jwtService.parseUserId(header.substring(7), "access");
            UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(userId, null, List.of());
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } catch (ApiException ex) {
            writeUnauthorized(response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 判断路径是否在免鉴权白名单内（精确匹配或带斜杠前缀）。 */
    private boolean isPublic(String path) {
        for (String prefix : PUBLIC_PREFIXES) {
            if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    /** 写出统一 401 JSON 响应。 */
    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(
            objectMapper.writeValueAsBytes(new ApiError("UNAUTHORIZED", "未登录或登录已过期"))
        );
        response.getOutputStream().flush();
    }
}
