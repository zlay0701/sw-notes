package com.zlay.sw.notes.dto;

import java.time.Instant;
import java.util.UUID;

/** 笔记列表项；搜索时 snippet 为命中上下文片段，非搜索时为 null。 */
public record NoteListItemResponse(
    UUID id,
    String title,
    String excerpt,
    Long folderId,
    String folderName,
    boolean pinned,
    boolean favorite,
    Instant updatedAt,
    String snippet
) {
}
