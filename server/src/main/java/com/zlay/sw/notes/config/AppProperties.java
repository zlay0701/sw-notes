package com.zlay.sw.notes.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 应用集中配置，全部来自环境变量（见 application.yml）。
 * 安全约束：secret / key 只允许内存读取，禁止出现在日志与异常信息中。
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
    String name,
    String version,
    boolean allowRegister,
    Cors cors,
    Jwt jwt,
    Wechat wechat,
    Storage storage,
    String cleanupCron
) {

    public record Cors(String allowedOrigins) {
        /** 解析逗号分隔的放行域名列表。 */
        public String[] origins() {
            return allowedOrigins == null || allowedOrigins.isBlank()
                ? new String[0]
                : allowedOrigins.split(",");
        }
    }

    public record Jwt(String secret, long accessExpirationMs, long refreshExpirationMs) {
    }

    public record Wechat(String appid, String secret) {
    }

    public record Storage(String type, String localDir, String publicBaseUrl, R2 r2) {
        public boolean isR2() {
            return "r2".equalsIgnoreCase(type);
        }
    }

    public record R2(String endpoint, String accessKey, String secretKey, String bucket) {
    }

    /** 本地签名 URL 的有效期，与规格书一致：1 小时。 */
    public static final Duration SIGNED_URL_TTL = Duration.ofHours(1);
}
