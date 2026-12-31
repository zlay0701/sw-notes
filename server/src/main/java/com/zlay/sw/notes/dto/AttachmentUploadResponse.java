package com.zlay.sw.notes.dto;

import java.util.UUID;

/** 图片上传成功响应；正文按 attachment://{id} 引用。 */
public record AttachmentUploadResponse(UUID id, Integer width, Integer height, long sizeBytes) {
}
