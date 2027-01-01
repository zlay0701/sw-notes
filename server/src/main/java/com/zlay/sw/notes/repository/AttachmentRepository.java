package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.domain.AttachmentEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 附件记录数据访问；换签名 URL 时必须按 userId 校验归属。 */
public interface AttachmentRepository extends JpaRepository<AttachmentEntity, UUID> {

    /** 按 ID 与用户查找，防止跨用户读取附件。 */
    Optional<AttachmentEntity> findByIdAndUserId(UUID id, Long userId);

    /** 找出指定时间之前创建的全部附件，供孤儿清理定时任务筛选。 */
    List<AttachmentEntity> findAllByCreatedAtBefore(Instant threshold);

    /** 按笔记 ID 与用户查找关联附件。 */
    List<AttachmentEntity> findAllByNoteIdAndUserId(UUID noteId, Long userId);

    /** 按用户与存储路径查找，用于本地存储签名下载时校验归属。 */
    Optional<AttachmentEntity> findByStorageKeyAndUserId(String storageKey, Long userId);

    /** 删除单条附件记录。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AttachmentEntity a where a.id = :id and a.userId = :userId")
    int deleteByIdAndUserId(@Param("id") UUID id, @Param("userId") Long userId);

    /** 删除指定笔记的全部附件记录。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AttachmentEntity a where a.noteId = :noteId and a.userId = :userId")
    int deleteByNoteIdAndUserId(@Param("noteId") UUID noteId, @Param("userId") Long userId);
}
