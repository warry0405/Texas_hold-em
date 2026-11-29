package com.course.holdem.common;

import jakarta.servlet.http.HttpSession;
import java.security.SecureRandom;
import java.util.Base64;

/** Session-bound CSRF token, rotated after login and logout. */
public final class CsrfTokens {
    public static final String ATTRIBUTE = "CSRF_TOKEN";
    public static final String HEADER = "X-CSRF-TOKEN";
    private static final SecureRandom RANDOM = new SecureRandom();

    private CsrfTokens() { }

    public static String ensure(HttpSession session) {
        Object existing = session.getAttribute(ATTRIBUTE);
        if (existing instanceof String token) {
            return token;
        }
        String token = generate();
        session.setAttribute(ATTRIBUTE, token);
        return token;
    }

    public static String rotate(HttpSession session) {
        String token = generate();
        session.setAttribute(ATTRIBUTE, token);
        return token;
    }

    private static String generate() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
