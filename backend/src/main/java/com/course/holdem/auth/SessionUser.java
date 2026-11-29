package com.course.holdem.auth;

import com.course.holdem.common.ApiException;
import jakarta.servlet.http.HttpSession;

/** Authenticated user id bound to the servlet session. */
public final class SessionUser {
    public static final String ATTRIBUTE = "USER_ID";

    private SessionUser() { }

    public static Long id(HttpSession session) {
        Object value = session == null ? null : session.getAttribute(ATTRIBUTE);
        return value instanceof Long userId ? userId : null;
    }

    public static long require(HttpSession session) {
        Long userId = id(session);
        if (userId == null) {
            throw new ApiException(401, "UNAUTHENTICATED", "请先登录");
        }
        return userId;
    }

    public static void bind(HttpSession session, long userId) {
        session.setAttribute(ATTRIBUTE, userId);
    }

    public static void clear(HttpSession session) {
        if (session != null) {
            session.invalidate();
        }
    }
}
