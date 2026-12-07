package com.trustvault.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the project's {@code .env} file (KEY=value lines), the same file the application reads,
 * so the tests use the database password you already set there. Looks in the current folder and
 * its parent, because Maven runs the tests from {@code backend/} and the file is in the project root.
 */
final class DotEnv {

    private static final Map<String, String> VALUES = load(List.of(Path.of(".env"), Path.of("..", ".env")));

    private DotEnv() {
    }

    static String get(String key, String fallback) {
        String value = VALUES.get(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    static Map<String, String> load(List<Path> candidates) {
        for (Path file : candidates) {
            if (Files.isRegularFile(file)) {
                return parse(file);
            }
        }
        return Map.of();
    }

    private static Map<String, String> parse(Path file) {
        Map<String, String> values = new HashMap<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.strip();
                int equals = trimmed.indexOf('=');
                if (trimmed.isEmpty() || trimmed.startsWith("#") || equals <= 0) {
                    continue;
                }
                values.put(trimmed.substring(0, equals).strip(), trimmed.substring(equals + 1).strip());
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + file.toAbsolutePath(), e);
        }
        return values;
    }
}
