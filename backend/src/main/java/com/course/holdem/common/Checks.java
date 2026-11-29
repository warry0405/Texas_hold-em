package com.course.holdem.common;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Pattern;

/** Field rules from docs/01 section 4, applied before any database write. */
public final class Checks {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{4,24}");
    private static final Set<String> AVATARS = Set.of("avatar-01", "avatar-02", "avatar-03", "avatar-04",
            "avatar-05", "avatar-06", "avatar-07", "avatar-08");

    private Checks() { }

    public static String username(String raw) {
        if (raw == null || !USERNAME.matcher(raw).matches()) {
            throw validation("用户名需为4—24位字母、数字或下划线");
        }
        return raw;
    }

    public static String usernameNormalized(String raw) {
        return raw.toLowerCase(java.util.Locale.ROOT);
    }

    public static String password(String raw) {
        if (raw == null) {
            throw validation("密码不能为空");
        }
        int codePoints = raw.codePointCount(0, raw.length());
        if (codePoints < 8 || codePoints > 64) {
            throw validation("密码需为8—64个字符");
        }
        if (raw.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw validation("密码编码后不能超过72字节");
        }
        return raw;
    }

    public static String nickname(String raw) {
        if (raw == null) {
            throw validation("昵称不能为空");
        }
        String value = raw.strip();
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > 16 || value.codePoints().anyMatch(Character::isISOControl)) {
            throw validation("昵称需为1—16个非控制字符");
        }
        return value;
    }

    public static String avatar(String raw) {
        if (raw == null || !AVATARS.contains(raw)) {
            throw validation("头像编号无效");
        }
        return raw;
    }

    public static ApiException validation(String message) {
        return new ApiException(400, "VALIDATION_ERROR", message);
    }
}
