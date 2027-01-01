package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.domain.NoteEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 笔记数据访问。所有修改都在 WHERE 中带 userId，确保无法跨用户操作。
 * 置顶/收藏切换单独更新，不改 updated_at、不升 version（规格书第 5 节）。
 */
public interface NoteRepository extends JpaRepository<NoteEntity, UUID> {

    /** 按 ID 与用户查找笔记详情。 */
    Optional<NoteEntity> findByIdAndUserId(UUID id, Long userId);

    /** 判断笔记是否属于当前用户，用于附件上传时校验 noteId。 */
    boolean existsByIdAndUserId(UUID id, Long userId);

    /** 查询指定用户全部未删除笔记的正文，用于孤儿附件清理。 */
    @Query("select n.contentMd from NoteEntity n where n.userId = :userId and n.deletedAt is null")
    List<String> findAllActiveContentMd(@Param("userId") Long userId);

    /** 按文件夹统计未删除笔记数。 */
    long countByUserIdAndFolderIdAndDeletedAtIsNull(Long userId, Long folderId);

    /** 统计未分类笔记数。 */
    long countByUserIdAndFolderIdIsNullAndDeletedAtIsNull(Long userId);

    /** 统计回收站笔记数。 */
    long countByUserIdAndDeletedAtIsNotNull(Long userId);

    /** 统计全部未删除笔记数。 */
    long countByUserIdAndDeletedAtIsNull(Long userId);

    /** 统计置顶笔记数。 */
    long countByUserIdAndDeletedAtIsNullAndPinnedIsTrue(Long userId);

    /** 统计收藏笔记数。 */
    long countByUserIdAndDeletedAtIsNullAndFavoriteIsTrue(Long userId);

    /** 把笔记移入回收站，只更新删除时间与修改时间。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NoteEntity n set n.deletedAt = :now, n.updatedAt = :now "
        + "where n.id = :id and n.userId = :userId and n.deletedAt is null")
    int softDelete(@Param("id") UUID id, @Param("userId") Long userId, @Param("now") Instant now);

    /** 从回收站恢复笔记；原文件夹若已删除，其 folder_id 已在删文件夹时被置空。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NoteEntity n set n.deletedAt = null, n.updatedAt = :now "
        + "where n.id = :id and n.userId = :userId and n.deletedAt is not null")
    int restore(@Param("id") UUID id, @Param("userId") Long userId, @Param("now") Instant now);

    /** 切换置顶状态，不改 updated_at、不升 version。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NoteEntity n set n.pinned = :pinned "
        + "where n.id = :id and n.userId = :userId and n.deletedAt is null")
    int setPinned(@Param("id") UUID id, @Param("userId") Long userId, @Param("pinned") boolean pinned);

    /** 切换收藏状态，不改 updated_at、不升 version。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NoteEntity n set n.favorite = :favorite "
        + "where n.id = :id and n.userId = :userId and n.deletedAt is null")
    int setFavorite(@Param("id") UUID id, @Param("userId") Long userId, @Param("favorite") boolean favorite);

    /** 删除文件夹前，把其中笔记移到未分类（含回收站内的笔记，避免外键约束失败）。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update NoteEntity n set n.folderId = null "
        + "where n.userId = :userId and n.folderId = :folderId")
    int detachFolder(@Param("userId") Long userId, @Param("folderId") Long folderId);

    /** 彻底删除单篇回收站笔记。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from NoteEntity n where n.id = :id and n.userId = :userId and n.deletedAt is not null")
    int permanentDelete(@Param("id") UUID id, @Param("userId") Long userId);

    /** 清空当前用户的回收站，返回被删笔记 ID 列表以便连带清理图片。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from NoteEntity n where n.userId = :userId and n.deletedAt is not null")
    int permanentDeleteAllInTrash(@Param("userId") Long userId);

    /** 列出当前用户回收站内全部笔记 ID，用于清空回收站时清理图片。 */
    @Query("select n.id from NoteEntity n where n.userId = :userId and n.deletedAt is not null")
    List<UUID> findTrashIds(@Param("userId") Long userId);
}
