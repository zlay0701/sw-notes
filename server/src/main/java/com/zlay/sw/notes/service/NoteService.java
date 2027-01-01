package com.zlay.sw.notes.service;

import com.zlay.sw.notes.domain.AttachmentEntity;
import com.zlay.sw.notes.domain.NoteEntity;
import com.zlay.sw.notes.dto.NoteCreateRequest;
import com.zlay.sw.notes.dto.NoteDetailResponse;
import com.zlay.sw.notes.dto.NoteListItemResponse;
import com.zlay.sw.notes.dto.NoteSaveRequest;
import com.zlay.sw.notes.dto.PagedResponse;
import com.zlay.sw.notes.exception.ApiException;
import com.zlay.sw.notes.repository.FolderRepository;
import com.zlay.sw.notes.repository.NoteRepository;
import com.zlay.sw.notes.repository.NoteSearchDao;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 笔记核心服务：列表分页与全文搜索、新建/编辑/乐观锁冲突、置顶收藏、回收站与彻底删除。
 * 所有查询与修改都强制带 userId，禁止跨用户访问。
 */
@Service
public class NoteService {

    private static final String ATTACHMENT_MARKER = "attachment://";

    private final NoteRepository noteRepository;
    private final NoteSearchDao noteSearchDao;
    private final FolderRepository folderRepository;
    private final AttachmentService attachmentService;

    /**
     * 构造笔记服务。
     *
     * @param noteRepository 笔记仓库
     * @param noteSearchDao 列表与搜索 DAO
     * @param folderRepository 文件夹仓库（校验归属）
     * @param attachmentService 附件服务（彻底删除时连带清理图片）
     */
    public NoteService(NoteRepository noteRepository, NoteSearchDao noteSearchDao,
                       FolderRepository folderRepository, AttachmentService attachmentService) {
        this.noteRepository = noteRepository;
        this.noteSearchDao = noteSearchDao;
        this.folderRepository = folderRepository;
        this.attachmentService = attachmentService;
    }

    /**
     * 按分类与关键词分页查询笔记；关键词空格分隔且全部命中（AND），范围跟随 scope。
     *
     * @param userId 当前用户 ID
     * @param scope all | pinned | favorite | uncategorized | folder | trash
     * @param folderId scope=folder 时必填
     * @param q 搜索词
     * @param page 从 1 起
     * @param size 每页条数（上限 100）
     * @return 列表与总数
     */
    @Transactional(readOnly = true)
    public PagedResponse<NoteListItemResponse> list(long userId, String scope, Long folderId,
                                                    String q, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<String> keywords = parseKeywords(q);
        List<Map<String, Object>> rows = noteSearchDao.query(userId, scope, folderId, keywords, safePage, safeSize);
        long total = noteSearchDao.count(userId, scope, folderId, keywords);

        List<NoteListItemResponse> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String content = (String) row.get("content_md");
            items.add(new NoteListItemResponse(
                (UUID) row.get("id"),
                (String) row.get("title"),
                NoteTextHelper.extractExcerpt(content),
                (Long) row.get("folder_id"),
                (String) row.get("folder_name"),
                Boolean.TRUE.equals(row.get("pinned")),
                Boolean.TRUE.equals(row.get("favorite")),
                toInstant(row.get("updated_at")),
                keywords.isEmpty() ? null : NoteTextHelper.buildSnippet(content, keywords)
            ));
        }
        return new PagedResponse<>(items, total);
    }

    /**
     * 新建笔记；正文为空且不含图片标记时拒绝落库（规格书 3.1）。
     *
     * @param userId 当前用户 ID
     * @param request folderId 与 contentMd
     * @return 新建笔记详情
     */
    @Transactional
    public NoteDetailResponse create(long userId, NoteCreateRequest request) {
        String content = request.contentMd() == null ? "" : request.contentMd();
        if (!hasContent(content)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_NOTE", "空笔记不保存");
        }
        validateFolder(userId, request.folderId());

        NoteEntity note = new NoteEntity();
        note.setId(UUID.randomUUID());
        note.setUserId(userId);
        note.setFolderId(request.folderId());
        note.setContentMd(content);
        note.setTitle(NoteTextHelper.extractTitle(content));
        note.setPinned(false);
        note.setFavorite(false);
        note.setVersion(1);
        note = noteRepository.save(note);
        return toDetail(note);
    }

    /**
     * 获取笔记详情（回收站内笔记也可读取，前端按 deletedAt 置为只读）。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     * @return 笔记详情
     */
    @Transactional(readOnly = true)
    public NoteDetailResponse get(long userId, UUID id) {
        return toDetail(requireNote(userId, id));
    }

    /**
     * 保存正文与所属文件夹；version 不一致时返回 409 并附带最新笔记详情。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     * @param request contentMd、folderId、version
     * @return 更新后的笔记详情
     */
    @Transactional
    public NoteDetailResponse save(long userId, UUID id, NoteSaveRequest request) {
        NoteEntity note = requireNote(userId, id);
        if (note.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "IN_TRASH", "回收站内笔记不可编辑，请先恢复");
        }
        if (note.getVersion() != request.version()) {
            throw new ApiException(
                HttpStatus.CONFLICT, "VERSION_CONFLICT", "已在其他设备修改", toDetail(note));
        }
        String content = request.contentMd() == null ? "" : request.contentMd();
        if (!hasContent(content)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_NOTE", "空笔记不保存");
        }
        validateFolder(userId, request.folderId());

        note.setContentMd(content);
        note.setTitle(NoteTextHelper.extractTitle(content));
        note.setFolderId(request.folderId());
        note.setVersion(note.getVersion() + 1);
        // 截断到毫秒：PostgreSQL timestamptz 为微秒精度，避免保存响应与后续读取值出现亚毫秒差异
        note.setUpdatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        noteRepository.save(note);
        return toDetail(note);
    }

    /**
     * 切换置顶状态；不改 updated_at、不升 version。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     * @param pinned 目标状态
     */
    @Transactional
    public void setPinned(long userId, UUID id, boolean pinned) {
        if (noteRepository.setPinned(id, userId, pinned) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }
    }

    /**
     * 切换收藏状态；不改 updated_at、不升 version。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     * @param favorite 目标状态
     */
    @Transactional
    public void setFavorite(long userId, UUID id, boolean favorite) {
        if (noteRepository.setFavorite(id, userId, favorite) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }
    }

    /**
     * 把笔记移入回收站；图片保留不删。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     */
    @Transactional
    public void softDelete(long userId, UUID id) {
        if (noteRepository.softDelete(id, userId, Instant.now().truncatedTo(ChronoUnit.MILLIS)) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }
    }

    /**
     * 从回收站恢复笔记；原文件夹已删时其 folder_id 已在删文件夹时置空，自动进入未分类。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     * @return 恢复后的笔记详情
     */
    @Transactional
    public NoteDetailResponse restore(long userId, UUID id) {
        if (noteRepository.restore(id, userId, Instant.now().truncatedTo(ChronoUnit.MILLIS)) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "回收站内没有该笔记");
        }
        return get(userId, id);
    }

    /**
     * 彻底删除回收站内单篇笔记，并在事务提交后异步删除其图片。
     *
     * @param userId 当前用户 ID
     * @param id 笔记 ID
     */
    @Transactional
    public void permanentDelete(long userId, UUID id) {
        NoteEntity note = requireNote(userId, id);
        if (note.getDeletedAt() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "仅回收站内笔记可彻底删除");
        }
        List<AttachmentEntity> attachments = attachmentService.findByNote(userId, id);
        if (noteRepository.permanentDelete(id, userId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }
        scheduleAttachmentCleanup(attachments);
    }

    /**
     * 清空回收站，并在事务提交后异步删除相关图片。
     *
     * @param userId 当前用户 ID
     */
    @Transactional
    public void emptyTrash(long userId) {
        List<UUID> trashIds = noteRepository.findTrashIds(userId);
        List<AttachmentEntity> attachments = new ArrayList<>();
        for (UUID id : trashIds) {
            attachments.addAll(attachmentService.findByNote(userId, id));
        }
        noteRepository.permanentDeleteAllInTrash(userId);
        scheduleAttachmentCleanup(attachments);
    }

    /** 在数据库事务提交后才提交异步删图任务，避免读到未提交的删除结果。 */
    private void scheduleAttachmentCleanup(List<AttachmentEntity> attachments) {
        if (attachments.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                attachmentService.deleteObjectsAndRecordsAsync(attachments);
            }
        });
    }

    /** 按空格拆分搜索词；忽略空词，全部关键词以 AND 连接。 */
    private List<String> parseKeywords(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        return Arrays.stream(q.trim().split("\\s+"))
            .filter(word -> !word.isEmpty())
            .toList();
    }

    /** 正文非空或包含图片标记才认为可保存。 */
    private boolean hasContent(String content) {
        return !content.isBlank() || content.contains(ATTACHMENT_MARKER);
    }

    /** 校验 folderId 属于当前用户。 */
    private void validateFolder(long userId, Long folderId) {
        if (folderId != null && folderRepository.findByUserIdAndId(userId, folderId).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "文件夹不存在");
        }
    }

    /** 按 ID 与用户读取笔记，不存在返回 404。 */
    private NoteEntity requireNote(long userId, UUID id) {
        if (id == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在");
        }
        return noteRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "笔记不存在"));
    }

    /** 实体转详情 DTO。 */
    private NoteDetailResponse toDetail(NoteEntity note) {
        return new NoteDetailResponse(
            note.getId(), note.getFolderId(), note.getTitle(), note.getContentMd(),
            note.isPinned(), note.isFavorite(), note.getVersion(),
            note.getDeletedAt(), note.getCreatedAt(), note.getUpdatedAt()
        );
    }

    /** 兼容 JdbcTemplate 在不同驱动下返回的时间类型，统一转 UTC Instant。 */
    private Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant();
        }
        return Instant.parse(value.toString());
    }
}
