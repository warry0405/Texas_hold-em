package com.course.holdem.common;

/** Uniform HTTP envelope: code/message/data/traceId. */
public record ApiResponse(String code, String message, Object data, String traceId) {
    public static ApiResponse ok(Object data) {
        return new ApiResponse("OK", "成功", data, TraceContext.current());
    }

    public static ApiResponse error(String code, String message) {
        return new ApiResponse(code, message, null, TraceContext.current());
    }
}
