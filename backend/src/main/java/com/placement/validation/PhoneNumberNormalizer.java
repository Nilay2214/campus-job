package com.placement.validation;

import java.util.List;

/**
 * Canonical phone number normalizer and validator for mobile OTP authentication.
 *
 * <p>Accepts common formatted Indian inputs (such as {@code +91 9876543210},
 * {@code 98765-43210}, and {@code (+91) 98765-43210}) as well as explicit
 * international E.164 inputs (beginning with {@code +}), and normalizes them into
 * a single canonical E.164 representation without routing non-Indian numbers to {@code +91}.</p>
 */
public final class PhoneNumberNormalizer {

    private static final String ALLOWED_INPUT_CHARS = "^[+0-9\\s\\-()]+$";
    private static final String CANONICAL_E164 = "^\\+[1-9]\\d{7,14}$";
    private static final String INDIAN_MOBILE_10 = "^[6-9]\\d{9}$";
    private static final String INDIAN_MOBILE_12 = "^91[6-9]\\d{9}$";
    private static final String CANONICAL_INDIAN_MOBILE = "^\\+91[6-9]\\d{9}$";

    private PhoneNumberNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Phone number is required");
        }

        String trimmed = raw.trim();
        if (!trimmed.matches(ALLOWED_INPUT_CHARS)) {
            throw invalidFormatException();
        }

        String stripped = trimmed.replaceAll("[\\s\\-()]", "");
        if (stripped.isEmpty()) {
            throw invalidFormatException();
        }

        // '+' may only appear as the leading E.164 prefix.
        int plusIndex = stripped.indexOf('+');
        if (plusIndex > 0 || (plusIndex == 0 && stripped.indexOf('+', 1) >= 0)) {
            throw invalidFormatException();
        }

        String canonical;
        if (stripped.startsWith("+")) {
            canonical = stripped;
        } else if (stripped.matches(INDIAN_MOBILE_10)) {
            canonical = "+91" + stripped;
        } else if (stripped.matches(INDIAN_MOBILE_12)) {
            canonical = "+" + stripped;
        } else {
            // Do not silently route arbitrary/non-Indian 10-digit numbers to +91.
            throw invalidFormatException();
        }

        if (!canonical.matches(CANONICAL_E164)) {
            throw invalidFormatException();
        }
        if (canonical.startsWith("+91") && !canonical.matches(CANONICAL_INDIAN_MOBILE)) {
            throw invalidFormatException();
        }

        return canonical;
    }

    public static boolean isValid(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            normalize(raw);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static boolean matchesAllowedCountry(String canonicalE164, List<String> allowedPrefixes) {
        if (canonicalE164 == null || allowedPrefixes == null || allowedPrefixes.isEmpty()) {
            return false;
        }
        for (String prefix : allowedPrefixes) {
            if (prefix != null && !prefix.isBlank() && canonicalE164.startsWith(prefix.trim())) {
                return true;
            }
        }
        return false;
    }

    private static IllegalArgumentException invalidFormatException() {
        return new IllegalArgumentException(
                "Invalid phone number format. Provide a 10-digit Indian mobile number or international E.164 format (e.g. +919876543210)."
        );
    }
}
