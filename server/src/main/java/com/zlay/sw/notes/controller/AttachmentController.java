package com.zlay.sw.notes.controller;

import com.zlay.sw.notes.dto.AttachmentResolveRequest;
import com.zlay.sw.notes.dto.AttachmentUploadResponse;
import com.zlay.sw.notes.dto.ResolvedAttachment;
import com.zlay.sw.notes.security.CurrentUser;
import com.zlay.sw.notes.service.AttachmentService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 图片附件接口，对应规格书 6.2 的 /api/attachments*。 */
@RestController
@RequestMapping("/api/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    /**
     * 构造控制器。
     *
     * @param attachmentService 附件服务
     */
    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    /** multipart 上传图片（字段 file，可选 noteId、width、height）。 */
    @PostMapping
    public AttachmentUploadResponse upload(@RequestParam("file") MultipartFile file,
                                           @RequestParam(required = false) UUID noteId,
                                           @RequestParam(required = false) Integer width,
                                           @RequestParam(required = false) Integer height) {
        return attachmentService.upload(CurrentUser.id(), file, noteId, width, height);
    }

    /** 批量换取临时签名 URL，只返回当前用户拥有的附件。 */
    @PostMapping("/resolve")
    public Map<String, ResolvedAttachment> resolve(@Valid @RequestBody AttachmentResolveRequest request) {
        return attachmentService.resolve(CurrentUser.id(), request);
    }
}
