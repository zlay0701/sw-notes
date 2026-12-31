package com.zlay.sw.notes.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务异常，携带 HTTP 状态码、错误码与可读提示；由 GlobalExceptionHandler 统一转换。
 * 可选 latestNote 仅在 409 版本冲突时填充。
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Object latestNote;

    /**
     * 构造业务异常。
     *
     * @param status HTTP 状态码
     * @param code 机器可读错误码
     * @param message 面向用户的可读信息
     */
    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null);
    }

    /**
     * 构造带附加数据的业务异常（例如 409 冲突带回最新笔记）。
     *
     * @param status HTTP 状态码
     * @param code 机器可读错误码
     * @param message 面向用户的可读信息
     * @param latestNote 附加数据
     */
    public ApiException(HttpStatus status, String code, String message, Object latestNote) {
        super(message);
        this.status = status;
        this.code = code;
        this.latestNote = latestNote;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public Object getLatestNote() {
        return latestNote;
    }
}
