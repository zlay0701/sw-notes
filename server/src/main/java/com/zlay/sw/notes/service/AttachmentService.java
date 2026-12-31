package com.zlay.sw.notes.service;

import com.zlay.sw.notes.config.AppProperties;
import com.zlay.sw.notes.domain.AttachmentEntity;
import com.zlay.sw.notes.dto.AttachmentResolveRequest;
import com.zlay.sw.notes.dto.AttachmentUploadResponse;
import com.zlay.sw.notes.dto.ResolvedAttachment;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.AttachmentRepository;
import com.zlay.sw.notes.repository.NoteRepository;
import com.zlay.sw.notes.storage.StorageService;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 图片附件服务：上传校验、按归属批量换签名 URL、删除与孤儿清理。
 * 安全约束：上限 10MB、校验文件头魔数与扩展名一致；
 * 换签名 URL 只返回属于当前用户的附件，绝不跨用户泄露。
 */
@Service
public class AttachmentService {

    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");

    private final AttachmentRepository attachmentRepository;
    private final NoteRepository noteRepository;
    private final StorageService storageService;

    /**
     * 构造附件服务。
     *
     * @param attachmentRepository 附件仓库
     * @param noteRepository 笔记仓库（孤儿扫描用）
     * @param storageService 存储抽象
     */
    public AttachmentService(AttachmentRepository attachmentRepository, NoteRepository noteRepository,
                             StorageService storageService) {
        this.attachmentRepository = attachmentRepository;
        this.noteRepository = noteRepository;
        this.storageService = storageService;
    }

    /**
     * 上传并保存一张图片。
     *
     * @param userId 当前用户 ID
     * @param file 上传文件（字段名 file）
     * @param noteId 可选：首次插入所在笔记 ID
     * @param clientWidth 可选：客户端压缩时得到的宽度
     * @param clientHeight 可选：客户端压缩时得到的高度
     * @return 附件 ID 与尺寸信息
     */
    @Transactional
    public AttachmentUploadResponse upload(long userId, MultipartFile file, UUID noteId,
                                           Integer clientWidth, Integer clientHeight) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "图片文件为空");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "单张图片不能超过 10MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "读取图片失败");
        }
        if (bytes.length > MAX_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE", "单张图片不能超过 10MB");
        }

        ImageHeaderInspector.Inspection inspected = ImageHeaderInspector.inspect(bytes);
        if (inspected == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "仅支持 jpg/png/gif/webp 图片");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = extensionOf(filename);
        if (ext.isEmpty() || !ext.equals(inspected.ext())
            || !inspected.mime().equals(ImageHeaderInspector.mimeOfExtension(ext))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "图片扩展名与实际格式不一致");
        }
        if (noteId != null && !noteRepository.existsByIdAndUserId(noteId, userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }

        UUID id = UUID.randomUUID();
        String month = LocalDate.ofInstant(Instant.now(), ZoneOffset.UTC).format(MONTH_FORMAT);
        String storageKey = "users/" + userId + "/" + month + "/" + id + "." + ext;
        storageService.store(storageKey, bytes, inspected.mime());

        AttachmentEntity entity = new AttachmentEntity();
        entity.setId(id);
        entity.setUserId(userId);
        entity.setNoteId(noteId);
        entity.setStorageKey(storageKey);
        entity.setMime(inspected.mime());
        entity.setSizeBytes(bytes.length);
        entity.setWidth(inspected.width() != null ? inspected.width() : clientWidth);
        entity.setHeight(inspected.height() != null ? inspected.height() : clientHeight);
        attachmentRepository.save(entity);

        return new AttachmentUploadResponse(id, entity.getWidth(), entity.getHeight(), entity.getSizeBytes());
    }

    /**
     * 批量换取临时签名 URL；只返回当前用户拥有的附件（有效期 1 小时）。
     *
     * @param userId 当前用户 ID
     * @param request 附件 ID 列表
     * @return id -> {url, expiresAt} 映射
     */
    @Transactional(readOnly = true)
    public Map<String, ResolvedAttachment> resolve(long userId, AttachmentResolveRequest request) {
        Map<String, ResolvedAttachment> result = new LinkedHashMap<>();
        if (request.ids() == null || request.ids().isEmpty()) {
            return result;
        }
        Instant expiresAt = Instant.now().plus(AppProperties.SIGNED_URL_TTL);
        for (UUID id : request.ids()) {
            if (id == null) {
                continue;
            }
            // 按 userId 过滤，跨用户 ID 直接忽略，不泄露存在性
            attachmentRepository.findByIdAndUserId(id, userId).ifPresent(attachment -> {
                String url = storageService.createSignedUrl(
                    attachment.getStorageKey(), userId, AppProperties.SIGNED_URL_TTL);
                result.put(id.toString(), new ResolvedAttachment(url, expiresAt));
            });
        }
        return result;
    }

    /**
     * 异步删除一批附件的对象与数据库记录；由调用方在笔记事务提交后触发。
     *
     * @param attachments 待删除附件列表
     */
    @Async
    public void deleteObjectsAndRecordsAsync(List<AttachmentEntity> attachments) {
        for (AttachmentEntity attachment : attachments) {
            deleteNow(attachment);
        }
    }

    /**
     * 每日孤儿附件清理：删除「正文已不引用且创建超过 7 天」的附件与对象。
     * 保留 7 天是为了防止用户刚删掉图片标记后误操作，符合规格书 3.2。
     */
    @Transactional
    public void cleanupOrphans() {
        Instant threshold = Instant.now().minus(java.time.Duration.ofDays(7));
        List<AttachmentEntity> candidates = attachmentRepository.findAllByCreatedAtBefore(threshold);
        if (candidates.isEmpty()) {
            return;
        }
        Map<Long, String> activeContentByUser = new HashMap<>();
        for (AttachmentEntity candidate : candidates) {
            activeContentByUser.computeIfAbsent(candidate.getUserId(),
                userId -> String.join("\n", noteRepository.findAllActiveContentMd(userId)));
        }
        for (AttachmentEntity candidate : candidates) {
            String reference = "attachment://" + candidate.getId();
            String activeContent = activeContentByUser.getOrDefault(candidate.getUserId(), "");
            if (!activeContent.contains(reference)) {
                deleteNow(candidate);
            }
        }
    }

    /** 同步删除单个附件对象与记录；对象删除失败时也继续删记录，避免孤儿记录堆积。 */
    private void deleteNow(AttachmentEntity attachment) {
        try {
            storageService.delete(attachment.getStorageKey());
        } catch (RuntimeException ignored) {
            // 对象可能已被删除；不中断数据库记录清理
        }
        attachmentRepository.deleteByIdAndUserId(attachment.getId(), attachment.getUserId());
    }

    /** 提取文件名最后一个点之后的扩展名并转小写；无扩展名返回空串。 */
    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1
            ? ""
            : filename.substring(dot + 1).toLowerCase();
    }

    /** 列出指定用户与笔记关联的附件，供彻底删除笔记时清理。 */
    public List<AttachmentEntity> findByNote(long userId, UUID noteId) {
        return new ArrayList<>(attachmentRepository.findAllByNoteIdAndUserId(noteId, userId));
    }
}
