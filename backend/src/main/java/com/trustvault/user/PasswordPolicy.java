package com.trustvault.user;

import java.nio.charset.StandardCharsets;

import com.trustvault.common.ApiException;

/**
 * 12 characters minimum. 72 bytes maximum because bcrypt silently ignores everything after
 * byte 72: two long passwords sharing their first 72 bytes would otherwise both work.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void check(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("Password must be at least " + MIN_LENGTH + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw ApiException.badRequest("Password must be at most " + MAX_BYTES + " bytes");
        }
    }
}
