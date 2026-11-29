package com.course.holdem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Supplies the local MySQL password to Spring tests without committing it. */
public final class TestDb {
    private TestDb() { }

    public static void registerPassword(DynamicPropertyRegistry registry) {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) {
            password = fromEnvFile();
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "DB_PASSWORD is missing. Copy backend/.env.example to backend/.env.local and set the password.");
        }
        final String value = password;
        registry.add("spring.datasource.password", () -> value);
    }

    private static String fromEnvFile() {
        List<Path> candidates = List.of(
                Path.of(".env.local"),
                Path.of("backend", ".env.local"),
                Path.of("..", "backend", ".env.local"));
        for (Path path : candidates) {
            if (!Files.isRegularFile(path)) {
                continue;
            }
            try {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    String trimmed = line.strip();
                    if (trimmed.startsWith("DB_PASSWORD=")) {
                        return trimmed.substring("DB_PASSWORD=".length()).strip();
                    }
                }
            } catch (IOException ignored) {
                // Try the next candidate.
            }
        }
        return null;
    }
}
