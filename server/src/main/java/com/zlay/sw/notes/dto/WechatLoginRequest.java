package com.zlay.sw.notes.dto;

import jakarta.validation.constraints.NotBlank;

/** 微信小程序登录请求：code 由 uni.login 获取，仅在后端换 openid。 */
public record WechatLoginRequest(@NotBlank String code) {
}
