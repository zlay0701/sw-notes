package com.zlay.sw.notes.security;

import com.zlay.sw.notes.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** 从 SecurityContext 读取当前登录用户 ID 的工具类。 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * 获取当前请求的登录用户 ID。
     *
     * @return 用户 ID
     */
    public static long id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Long userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "未登录或登录已过期");
        }
        return userId;
    }
}
