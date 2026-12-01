package com.itgig.common;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * SPEC §6.1 统一响应封装：{code, message, data, timestamp}，成功 code=0。
 */
@JsonPropertyOrder({"code", "message", "data", "timestamp"})
public record ApiResponse<T>(int code, String message, T data, long timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data, System.currentTimeMillis());
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, System.currentTimeMillis());
    }
}
