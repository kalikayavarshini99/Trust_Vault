package com.trustvault.storage;

import java.util.UUID;
import java.util.regex.Pattern;

/** Storage keys are random and carry no filename, user ID or path the client chose. */
public final class StorageKeys {

    private static final Pattern VALID = Pattern.compile(
            "docs/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private StorageKeys() {
    }

    public static String newKey() {
        return "docs/" + UUID.randomUUID();
    }

    public static String requireValid(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return key;
    }
}
