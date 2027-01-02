package com.zlay.sw.notes.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.exception.ApiException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 本地存储签名与路径安全测试：不依赖 Spring 容器，可随时运行。 */
class LocalStorageServiceTest {

    @TempDir
    Path tempDir;

    /** 构造仅含测试占位值的配置；真实密钥始终来自环境变量。 */
    private AppProperties testProperties() {
        return new AppProperties(
            "sw-notes", "0.1.0", true,
            new AppProperties.Cors("http://localhost:5173"),
            new AppProperties.Jwt("test-only-secret-at-least-32-characters", 3600000L, 2592000000L),
            new AppProperties.Wechat("", ""),
            new AppProperties.Storage("local", tempDir.toString(), "http://localhost:5172",
                new AppProperties.R2("", "", "", "sw-notes-images")),
            "0 0 3 * * *"
        );
    }

    /** 解析签名 URL 中的查询参数。 */
    private Map<String, String> parseQuery(String url) {
        Map<String, String> result = new HashMap<>();
        String[] pairs = url.split("\\?", 2)[1].split("&");
        for (String pair : pairs) {
            String[] kv = pair.split("=", 2);
            result.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return result;
    }

    @Test
    void signatureBindsUserPathAndExpiration() {
        LocalStorageService service = new LocalStorageService(testProperties());
        String key = "users/42/2026/12/abc.png";
        String url = service.createSignedUrl(key, 42L, Duration.ofHours(1));
        Map<String, String> params = parseQuery(url);
        long expiresAt = Long.parseLong(params.get("exp"));

        assertTrue(url.startsWith("http://localhost:5172/api/attachments/local?userId=42"));
        assertTrue(service.verifySignature(42L, key, expiresAt, params.get("sig")));
        // 换用户、换路径、过期、篡改签名都必须拒绝，防止越权读取他人图片
        assertFalse(service.verifySignature(43L, key, expiresAt, params.get("sig")));
        assertFalse(service.verifySignature(42L, "users/42/2026/12/other.png", expiresAt, params.get("sig")));
        assertFalse(service.verifySignature(42L, key, expiresAt - 7200, params.get("sig")));
        assertFalse(service.verifySignature(42L, key, expiresAt, params.get("sig") + "x"));
    }

    @Test
    void storeReadDeleteAndRejectPathTraversal() {
        LocalStorageService service = new LocalStorageService(testProperties());
        String key = "users/42/2026/12/abc.png";
        byte[] data = new byte[]{1, 2, 3, 4};

        service.store(key, data, "image/png");
        assertArrayEquals(data, service.read(key));
        service.delete(key);
        assertThrows(ApiException.class, () -> service.read(key));

        assertThrows(ApiException.class, () -> service.store("../escape.png", data, "image/png"));
        assertThrows(ApiException.class, () -> service.store("/abs/escape.png", data, "image/png"));
    }
}
