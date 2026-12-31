package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotBlank;

/** 账号密码登录请求。 */
public record LoginRequest(@NotBlank String username, @NotBlank String password) {
}
