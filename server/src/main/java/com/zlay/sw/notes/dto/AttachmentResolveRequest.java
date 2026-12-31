package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

/** 批量换取临时签名 URL 的请求；后端只返回属于当前用户的附件。 */
public record AttachmentResolveRequest(@NotNull List<UUID> ids) {
}
