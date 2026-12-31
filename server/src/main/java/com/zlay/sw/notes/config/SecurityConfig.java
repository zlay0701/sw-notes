package com.zlay.sw.notes.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zlay.sw.notes.dto.ApiError;
import com.zlay.sw.notes.security.AuthFilter;
import com.zlay.sw.notes.security.AuthRateLimiter;
import com.zlay.sw.notes.security.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Spring Security 配置：无状态 JWT 鉴权、关闭表单与 Basic 登录、启用白名单 CORS。 */
@Configuration
public class SecurityConfig {

    /**
     * 配置过滤链。
     *
     * @param http Spring Security 构建器
     * @param objectMapper 错误响应序列化器
     * @param jwtService JWT 校验服务
     * @return 安全过滤链
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper,
                                           JwtService jwtService) throws Exception {
        // 直接在过滤链内构造，避免作为 Servlet 全局 Filter 被重复注册执行
        AuthFilter authFilter = new AuthFilter(jwtService, objectMapper);
        AuthRateLimiter rateLimiter = new AuthRateLimiter(objectMapper);
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .cors(Customizer.withDefaults())
            // 与 AuthFilter 的白名单保持一致；否则 AuthFilter 放行后仍会被 AuthorizationFilter 拦截成 401
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(
                    "/api/health",
                    "/api/auth/register",
                    "/api/auth/login",
                    "/api/auth/wechat",
                    "/api/auth/refresh",
                    "/api/attachments/local"
                ).permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, exception) -> {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.setContentType("application/json;charset=UTF-8");
                response.getOutputStream().write(
                    objectMapper.writeValueAsBytes(new ApiError("UNAUTHORIZED", "未登录或登录已过期"))
                );
                response.getOutputStream().flush();
            }))
            .addFilterBefore(rateLimiter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(authFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    /** 密码摘要算法：BCrypt（规格书 6.3）。 */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
