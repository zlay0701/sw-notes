package com.zlay.sw.notes.storage;

import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.exception.ApiException;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.springframework.http.HttpStatus;

/**
 * 本地磁盘存储实现（开发/无 R2 时使用）。
 * 签名 URL 为带 HMAC 与过期时间的服务端下载地址；HMAC 密钥由 JWT_SECRET 派生，不新增密钥变量。
 * 安全约束：签名中包含 userId，下载时再查附件记录确认归属；路径严格限制在 localDir 内，防路径穿越。
 */
public class LocalStorageService implements StorageService {

    private final Path root;
    private final SecretKey hmacKey;
    private final String publicBaseUrl;

    /**
     * 构造本地存储服务。
     *
     * @param properties 应用配置
     */
    public LocalStorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().localDir()).toAbsolutePath().normalize();
        String secret = properties.jwt().secret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET 未配置或少于 32 个字符，拒绝启动");
        }
        this.hmacKey = Keys.hmacShaKeyFor(("local-storage:" + secret).getBytes(StandardCharsets.UTF_8));
        this.publicBaseUrl = properties.storage().publicBaseUrl();
    }

    @Override
    public void store(String storageKey, byte[] data, String mime) {
        try {
            Path target = resolveSafePath(storageKey);
            Files.createDirectories(target.getParent());
            Files.write(target, data);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "保存图片失败");
        }
    }

    @Override
    public String createSignedUrl(String storageKey, long userId, Duration ttl) {
        long expiresAt = Instant.now().plus(ttl).getEpochSecond();
        String signature = sign(userId, storageKey, expiresAt);
        String base = publicBaseUrl == null ? "" : publicBaseUrl.replaceAll("/+$", "");
        return base + "/api/attachments/local?userId=" + userId
            + "&key=" + URLEncoder.encode(storageKey, StandardCharsets.UTF_8)
            + "&exp=" + expiresAt
            + "&sig=" + URLEncoder.encode(signature, StandardCharsets.UTF_8);
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolveSafePath(storageKey));
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "删除图片失败");
        }
    }

    /**
     * 读取本地图片字节，供签名下载接口返回。
     *
     * @param storageKey 对象路径
     * @return 图片字节
     */
    public byte[] read(String storageKey) {
        try {
            return Files.readAllBytes(resolveSafePath(storageKey));
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "图片不存在");
        }
    }

    /**
     * 校验签名 URL 是否有效（签名匹配且未过期）。
     *
     * @param userId 签名中绑定的用户 ID
     * @param storageKey 对象路径
     * @param expiresAt 过期时间（Unix 秒）
     * @param signature 签名字符串
     * @return 校验通过返回 true
     */
    public boolean verifySignature(long userId, String storageKey, long expiresAt, String signature) {
        if (expiresAt < Instant.now().getEpochSecond()) {
            return false;
        }
        String expected = sign(userId, storageKey, expiresAt);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    /** 用 HMAC-SHA256 计算签名；绑定 userId、key 与过期时间，防止越权与篡改。 */
    private String sign(long userId, String storageKey, long expiresAt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            byte[] bytes = mac.doFinal((userId + "|" + storageKey + "|" + expiresAt).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } catch (Exception ex) {
            throw new IllegalStateException("计算签名失败", ex);
        }
    }

    /** 阻止 ../ 等路径穿越，确保最终路径位于配置的本地存储目录内。 */
    private Path resolveSafePath(String storageKey) {
        // storageKey 形如 users/{userId}/{yyyy}/{MM}/{uuid}.{ext}，允许点号但禁止连续的 ..
        if (storageKey == null || !storageKey.matches("[A-Za-z0-9/_.-]+") || storageKey.contains("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "附件路径不合法");
        }
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "附件路径不合法");
        }
        return target;
    }
}
