package com.zlay.sw.notes.dto;

import java.time.Instant;
import java.util.UUID;

/** 笔记完整详情，含乐观锁版本号 version。 */
public record NoteDetailResponse(
    UUID id,
    Long folderId,
    String title,
    String contentMd,
    boolean pinned,
    boolean favorite,
    int version,
    Instant deletedAt,
    Instant createdAt,
    Instant updatedAt
) {
}
