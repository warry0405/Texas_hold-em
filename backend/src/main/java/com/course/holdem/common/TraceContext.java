package com.course.holdem.common;

import java.util.UUID;

/** Per-request trace id shared by the envelope and the response header. */
public final class TraceContext {
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TraceContext() { }

    public static void set(String traceId) {
        CURRENT.set(traceId);
    }

    public static String current() {
        String value = CURRENT.get();
        return value == null ? UUID.randomUUID().toString().replace("-", "") : value;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
