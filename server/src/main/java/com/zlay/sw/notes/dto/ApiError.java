package com.zlay.sw.notes.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 统一错误响应体：{ "code": "错误码", "message": "可读信息" }。
 * 冲突（409）时额外携带 latestNote，供客户端拉取最新版而不静默覆盖。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(String code, String message, Object latestNote) {

    /** 构造不含附加数据的错误响应。 */
    public ApiError(String code, String message) {
        this(code, message, null);
    }
}
