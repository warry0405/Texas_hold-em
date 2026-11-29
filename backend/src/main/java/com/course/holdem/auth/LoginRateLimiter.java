package com.course.holdem.auth;

import com.course.holdem.common.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Limits failed logins per IP + username: 10 attempts in 5 minutes. */
@Component
@Profile("formal")
public class LoginRateLimiter {
    private static final int LIMIT = 10;
    private static final Duration WINDOW = Duration.ofMinutes(5);

    private record Window(Instant start, int failures) { }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String ip, String normalizedUsername) {
        String key = ip + "|" + normalizedUsername;
        Window window = windows.get(key);
        if (window != null && Duration.between(window.start(), Instant.now()).compareTo(WINDOW) < 0
                && window.failures() >= LIMIT) {
            throw new ApiException(429, "RATE_LIMITED", "尝试次数过多，请稍后再试");
        }
    }

    public void failed(String ip, String normalizedUsername) {
        String key = ip + "|" + normalizedUsername;
        windows.compute(key, (ignored, window) -> {
            Instant now = Instant.now();
            if (window == null || Duration.between(window.start(), now).compareTo(WINDOW) >= 0) {
                return new Window(now, 1);
            }
            return new Window(window.start(), window.failures() + 1);
        });
    }

    public void succeeded(String ip, String normalizedUsername) {
        windows.remove(ip + "|" + normalizedUsername);
    }
}
