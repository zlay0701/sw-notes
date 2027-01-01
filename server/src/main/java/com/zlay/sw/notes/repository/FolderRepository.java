package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.domain.FolderEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 文件夹数据访问；每个方法都必须带 userId 限定，禁止跨用户访问。 */
public interface FolderRepository extends JpaRepository<FolderEntity, Long> {

    /** 列出指定用户的全部文件夹，按排序值与创建时间升序。 */
    List<FolderEntity> findAllByUserIdOrderBySortAscCreatedAtAsc(Long userId);

    /** 按用户与文件夹 ID 查找。 */
    Optional<FolderEntity> findByUserIdAndId(Long userId, Long id);

    /** 按用户与名称查找，用于同名拦截。 */
    Optional<FolderEntity> findByUserIdAndName(Long userId, String name);

    /**
     * 删除指定用户的文件夹行。
     * 调用方必须在同一事务内先把该文件夹下笔记的 folder_id 置 NULL（满足外键约束）。
     *
     * @return 实际删除的行数
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FolderEntity f where f.userId = :userId and f.id = :id")
    int deleteByUserIdAndId(@Param("userId") Long userId, @Param("id") Long id);
}
