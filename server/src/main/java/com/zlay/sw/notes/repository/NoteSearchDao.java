package com.zlay.sw.notes.repository;

import com.zlay.sw.notes.exception.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 笔记列表与全文搜索查询，使用参数化原生 SQL。
 * 设计说明：规格书要求 pg_trgm GIN 索引 + ILIKE，且多关键词空格分隔全部命中（AND）；
 * 原生 SQL 能直接使用 ILIKE 命中 GIN 索引，避免 JPA Criteria 的 lower() 使索引失效。
 * 安全约束：所有值都通过 ? 占位符传入，关键词中的 % 与 _ 做转义，杜绝 SQL 注入与通配符误匹配。
 */
@Repository
public class NoteSearchDao {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 构造查询 DAO。
     *
     * @param jdbcTemplate Spring JDBC 模板
     */
    public NoteSearchDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 按当前分类与关键词分页查询笔记列表。
     *
     * @param userId 当前用户 ID（强制隔离）
     * @param scope all | pinned | favorite | uncategorized | folder | trash
     * @param folderId scope=folder 时必填
     * @param keywords 全部需要命中的关键词
     * @param page 从 1 起
     * @param size 每页条数
     * @return 行数据列表，字段含 id/title/content_md/folder_id/folder_name/pinned/favorite/updated_at
     */
    public List<Map<String, Object>> query(long userId, String scope, Long folderId,
                                           List<String> keywords, int page, int size) {
        StringBuilder sql = new StringBuilder("""
            SELECT n.id, n.title, n.content_md, n.folder_id, f.name AS folder_name,
                   n.pinned, n.favorite,
                   to_char(n.updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') AS updated_at
            FROM notes n LEFT JOIN folders f ON f.id = n.folder_id
            WHERE n.user_id = ?
            """);
        List<Object> params = new ArrayList<>();
        params.add(userId);
        appendScope(sql, params, scope, folderId);
        appendKeywords(sql, params, keywords);
        sql.append(" ORDER BY n.pinned DESC, n.updated_at DESC, n.id DESC LIMIT ? OFFSET ?");
        params.add(size);
        params.add((page - 1) * size);
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    /**
     * 统计相同条件下符合条件的笔记总数。
     *
     * @param userId 当前用户 ID
     * @param scope 分类视图
     * @param folderId scope=folder 时必填
     * @param keywords 关键词列表
     * @return 总数
     */
    public long count(long userId, String scope, Long folderId, List<String> keywords) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM notes n WHERE n.user_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(userId);
        appendScope(sql, params, scope, folderId);
        appendKeywords(sql, params, keywords);
        Long total = jdbcTemplate.queryForObject(sql.toString(), Long.class, params.toArray());
        return total == null ? 0L : total;
    }

    /** 追加分类视图条件；回收站与常规视图严格互斥。 */
    private void appendScope(StringBuilder sql, List<Object> params, String scope, Long folderId) {
        switch (scope) {
            case "all" -> sql.append(" AND n.deleted_at IS NULL");
            case "pinned" -> sql.append(" AND n.deleted_at IS NULL AND n.pinned = TRUE");
            case "favorite" -> sql.append(" AND n.deleted_at IS NULL AND n.favorite = TRUE");
            case "uncategorized" -> sql.append(" AND n.deleted_at IS NULL AND n.folder_id IS NULL");
            case "folder" -> {
                if (folderId == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "缺少 folderId");
                }
                sql.append(" AND n.deleted_at IS NULL AND n.folder_id = ?");
                params.add(folderId);
            }
            case "trash" -> sql.append(" AND n.deleted_at IS NOT NULL");
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "无效的 scope");
        }
    }

    /** 多关键词 AND：每个词都须在标题或正文中命中。 */
    private void appendKeywords(StringBuilder sql, List<Object> params, List<String> keywords) {
        for (String keyword : keywords) {
            String escaped = keyword
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
            String pattern = "%" + escaped + "%";
            sql.append(" AND (n.title ILIKE ? ESCAPE '\\' OR n.content_md ILIKE ? ESCAPE '\\')");
            params.add(pattern);
            params.add(pattern);
        }
    }
}
