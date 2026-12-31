package com.zlay.sw.notes.dto;

/** 登录/注册/刷新返回的 JWT 令牌对。 */
public record TokenPair(String accessToken, String refreshToken, String tokenType) {

    /** 默认使用 Bearer 类型。 */
    public TokenPair(String accessToken, String refreshToken) {
        this(accessToken, refreshToken, "Bearer");
    }
}
