package com.eldercare.common;

import java.time.LocalDateTime;
import java.time.ZoneId;

public record ApiResponse<T>(int code, String message, T data, LocalDateTime timestamp) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data, LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null, LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    }
}
