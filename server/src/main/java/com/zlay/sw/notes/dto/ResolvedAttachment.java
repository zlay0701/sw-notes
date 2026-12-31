package com.zlay.sw.notes.dto;

import java.time.Instant;

/** 附件临时签名 URL 与过期时间（ISO 8601 UTC）。 */
public record ResolvedAttachment(String url, Instant expiresAt) {
}
