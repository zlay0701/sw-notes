package com.zlay.sw.notes.security;

import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.exception.ApiException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * JWT access/refresh token 的签发与校验。
 * 安全约束：签名密钥只从环境变量 JWT_SECRET 读取（至少 32 字符），绝不落日志；
 * access 与 refresh 通过 type 声明隔离，防止 refresh token 被当作 access 使用。
 */
@Service
public class JwtService {

    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    /**
     * 构造服务并在启动时校验密钥强度，避免弱密钥运行。
     *
     * @param properties 应用配置
     */
    public JwtService(AppProperties properties) {
        String secret = properties.jwt().secret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET 未配置或少于 32 个字符，拒绝启动");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMs = properties.jwt().accessExpirationMs();
        this.refreshExpirationMs = properties.jwt().refreshExpirationMs();
    }

    /**
     * 签发 access token。
     *
     * @param userId 用户 ID
     * @return JWT 字符串
     */
    public String generateAccessToken(long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("type", TYPE_ACCESS)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusMillis(accessExpirationMs)))
            .signWith(key)
            .compact();
    }

    /**
     * 签发 refresh token；jti 用于生成唯一哈希以便在数据库中追踪与轮换。
     *
     * @param userId 用户 ID
     * @param jti 唯一标识
     * @return JWT 字符串
     */
    public String generateRefreshToken(long userId, String jti) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .id(jti)
            .claim("type", TYPE_REFRESH)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusMillis(refreshExpirationMs)))
            .signWith(key)
            .compact();
    }

    /**
     * 校验 token 签名、有效期与类型，并解析用户 ID。
     *
     * @param token JWT 字符串
     * @param expectedType 期望的 type 声明（access 或 refresh）
     * @return 用户 ID
     */
    public long parseUserId(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
            if (!expectedType.equals(claims.get("type", String.class))) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "凭证类型不正确");
            }
            return Long.parseLong(claims.getSubject());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "登录已过期，请重新登录");
        }
    }

    /** 获取 refresh token 的有效期毫秒数，供持久化过期时间使用。 */
    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }
}
