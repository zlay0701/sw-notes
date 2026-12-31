package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotNull;

/** 保存/移动笔记请求；version 用于乐观锁冲突检测。 */
public record NoteSaveRequest(
    @NotNull String contentMd,
    Long folderId,
    @NotNull Integer version
) {
}
