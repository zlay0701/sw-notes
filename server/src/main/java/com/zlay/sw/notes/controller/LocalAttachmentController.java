package com.zlay.sw.notes.controller;

import com.zlay.sw.notes.domain.AttachmentEntity;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.AttachmentRepository;
import com.zlay.sw.notes.storage.LocalStorageService;
import com.zlay.sw.notes.storage.StorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 本地存储模式下的签名图片下载接口（免 JWT，靠 HMAC 签名与附件归属校验）。
 * 安全约束：先验签（含 userId 与过期时间），再确认该用户确实拥有该存储路径的附件记录，
 * 防止伪造签名或越权读取他人图片；R2 模式下本接口直接返回 404。
 */
@RestController
@RequestMapping("/api/attachments/local")
public class LocalAttachmentController {

    private final StorageService storageService;
    private final AttachmentRepository attachmentRepository;

    /**
     * 构造控制器。
     *
     * @param storageService 当前生效的唯一存储实现
     * @param attachmentRepository 附件仓库
     */
    public LocalAttachmentController(StorageService storageService, AttachmentRepository attachmentRepository) {
        this.storageService = storageService;
        this.attachmentRepository = attachmentRepository;
    }

    /**
     * 下载签名图片。
     *
     * @param userId 签名中绑定的用户 ID
     * @param key 对象路径
     * @param exp 过期时间（Unix 秒），参数名须与签名 URL 中的 exp 一致
     * @param sig HMAC 签名，参数名须与签名 URL 中的 sig 一致
     * @return 图片字节与 MIME 类型
     */
    @GetMapping
    public ResponseEntity<byte[]> download(@RequestParam long userId, @RequestParam String key,
                                           @RequestParam long exp, @RequestParam String sig) {
        if (!(storageService instanceof LocalStorageService localStorage)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "本地存储未启用");
        }
        if (!localStorage.verifySignature(userId, key, exp, sig)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "图片链接无效或已过期");
        }
        AttachmentEntity attachment = attachmentRepository.findByStorageKeyAndUserId(key, userId)
            .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权访问该图片"));
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(attachment.getMime()))
            .body(localStorage.read(key));
    }
}
