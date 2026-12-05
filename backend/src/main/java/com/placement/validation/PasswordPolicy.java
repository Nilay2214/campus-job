package com.placement.validation;

import java.nio.charset.StandardCharsets;

/**
 * Centralized password policy enforcing minimum length and BCrypt-safe maximum UTF-8 byte length (72 bytes).
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BCRYPT_BYTES = 72;

    private PasswordPolicy() {
    }

    /**
     * Validates a candidate password (for registration, password reset, and admin bootstrap).
     * Rejects null, blank/whitespace-only values, passwords shorter than 8 characters,
     * and passwords exceeding 72 UTF-8 bytes (where BCrypt would silently truncate).
     */
    public static void validateNewPassword(String password) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }
        if (password.length() < MIN_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_LENGTH + " characters");
        }
        if (utf8ByteLength(password) > MAX_BCRYPT_BYTES) {
            throw new IllegalArgumentException("Password must not exceed " + MAX_BCRYPT_BYTES + " bytes");
        }
    }

    public static boolean isValidNewPassword(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_LENGTH) {
            return false;
        }
        return utf8ByteLength(password) <= MAX_BCRYPT_BYTES;
    }

    public static int utf8ByteLength(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }
}
