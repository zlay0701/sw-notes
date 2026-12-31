package com.zlay.sw.notes.storage;

import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.exception.ApiException;
import java.net.URI;
import java.time.Duration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import org.springframework.http.HttpStatus;

/**
 * Cloudflare R2 存储实现（S3 兼容接口），生成 1 小时有效的预签名 GET URL。
 * 安全约束：AccessKey/SecretKey 只从环境变量读取并仅驻留内存，绝不打印日志或返回前端。
 */
public class R2StorageService implements StorageService {

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;

    /**
     * 构造 R2 客户端与预签名器。
     *
     * @param r2 R2 配置
     */
    public R2StorageService(AppProperties.R2 r2) {
        if (r2.endpoint() == null || r2.endpoint().isBlank()
            || r2.accessKey() == null || r2.accessKey().isBlank()
            || r2.secretKey() == null || r2.secretKey().isBlank()) {
            throw new IllegalStateException("STORAGE_TYPE=r2 时必须配置 R2_ENDPOINT / R2_ACCESS_KEY / R2_SECRET_KEY");
        }
        this.bucket = r2.bucket();
        AwsBasicCredentials credentials = AwsBasicCredentials.create(r2.accessKey(), r2.secretKey());
        StaticCredentialsProvider credentialsProvider = StaticCredentialsProvider.create(credentials);
        S3Configuration serviceConfig = S3Configuration.builder().pathStyleAccessEnabled(true).build();
        this.s3Client = S3Client.builder()
            .endpointOverride(URI.create(r2.endpoint()))
            .region(Region.of("auto"))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(serviceConfig)
            .build();
        this.presigner = S3Presigner.builder()
            .endpointOverride(URI.create(r2.endpoint()))
            .region(Region.of("auto"))
            .credentialsProvider(credentialsProvider)
            .serviceConfiguration(serviceConfig)
            .build();
    }

    @Override
    public void store(String storageKey, byte[] data, String mime) {
        try {
            s3Client.putObject(
                PutObjectRequest.builder().bucket(bucket).key(storageKey).contentType(mime).build(),
                RequestBody.fromBytes(data)
            );
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "保存图片失败");
        }
    }

    @Override
    public String createSignedUrl(String storageKey, long userId, Duration ttl) {
        // R2 的预签名 URL 本身不可伪造且限时；归属校验在 /api/attachments/resolve 按 userId 完成
        try {
            GetObjectRequest request = GetObjectRequest.builder().bucket(bucket).key(storageKey).build();
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(request)
                .build();
            return presigner.presignGetObject(presignRequest).url().toString();
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "生成图片地址失败");
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR", "删除图片失败");
        }
    }
}
