package com.lwx.iosanimalbackend.common;

public record ApiResponse<T>(int code, String message, T data, String requestId) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data, RequestContext.getRequestId());
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "ok", null, RequestContext.getRequestId());
    }

    public static ApiResponse<Void> fail(int code, String message) {
        return new ApiResponse<>(code, message, null, RequestContext.getRequestId());
    }
}
