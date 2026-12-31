package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 微信首登用户补设用户名与密码的请求。 */
public record SetPasswordRequest(
    @NotBlank @Size(min = 3, max = 64) String username,
    @NotBlank @Size(min = 8, max = 128) String password
) {
}
