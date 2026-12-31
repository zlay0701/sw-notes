package com.zlay.sw.notes.dto;

/** GET /api/auth/me 的当前账号信息。 */
public record AuthMeResponse(Long id, String username, boolean hasWechat, boolean hasPassword) {
}
