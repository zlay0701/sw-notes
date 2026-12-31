package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotBlank;

/** 刷新令牌请求；旧 refresh token 会被轮换作废。 */
public record RefreshRequest(@NotBlank String refreshToken) {
}
