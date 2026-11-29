package com.course.holdem.room;

import com.course.holdem.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** JSON field validation for room HTTP bodies and WebSocket commands. */
final class Wire {
    private Wire() { }

    static Map<String, Object> map(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    static String text(JsonNode object, String key) {
        if (object == null || !object.path(key).isTextual()) {
            throw invalid("字段必须为字符串：" + key);
        }
        return object.path(key).asText();
    }

    static void fields(JsonNode object, Set<String> required, Set<String> optional) {
        if (object == null || !object.isObject()) {
            throw invalid("请求应为JSON对象");
        }
        for (String name : required) {
            if (!object.has(name)) {
                throw invalid("缺少字段：" + name);
            }
        }
        object.fieldNames().forEachRemaining(name -> {
            if (!required.contains(name) && !optional.contains(name)) {
                throw invalid("不接受字段：" + name);
            }
        });
    }

    static String clean(String raw, int maximum) {
        String value = raw.strip();
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > maximum || value.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid("文本长度或字符不符合要求");
        }
        return value;
    }

    static String uuid(JsonNode object, String key) {
        String text = text(object, key);
        if (!text.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw invalid("无效UUID：" + key);
        }
        return text;
    }

    static long integer(JsonNode object, String key) {
        JsonNode value = object.path(key);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() < 0
                || value.asLong() > 9_007_199_254_740_991L) {
            throw invalid("字段必须为安全非负整数：" + key);
        }
        return value.asLong();
    }

    static ApiException invalid(String message) {
        return new ApiException(400, "VALIDATION_ERROR", message);
    }
}
