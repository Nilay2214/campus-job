package com.placement.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fails fast at startup when required configuration or production security secrets
 * are missing, weak, or left at development defaults.
 *
 * <p>Never logs secret values, passwords, tokens, or connection credentials.</p>
 */
@Configuration
public class EnvConfigValidator {

    private static final Logger log = LoggerFactory.getLogger(EnvConfigValidator.class);

    private static final int MIN_JWT_SECRET_BYTES = 32;
    private static final int MIN_JWT_DISTINCT_CHARS = 8;

    private final Environment environment;

    public EnvConfigValidator(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        List<String> errors = new ArrayList<>();

        String dbPassword = firstNonBlank(property("DB_PASSWORD"), property("SPRING_DATASOURCE_PASSWORD"),
                property("spring.datasource.password"));
        if (isBlank(dbPassword)) {
            errors.add("DB_PASSWORD (or SPRING_DATASOURCE_PASSWORD) must be configured");
        }

        boolean prod = profilesContain("prod");
        String jwtSecret = firstNonBlank(property("app.jwt.secret"), property("JWT_SECRET"));

        if (!isBlank(jwtSecret) && jwtSecret.trim().getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
            errors.add("JWT_SECRET must be at least " + MIN_JWT_SECRET_BYTES + " UTF-8 bytes");
        }

        if (prod) {
            validateProductionSecrets(errors, jwtSecret, dbPassword);
            validateProductionDatabase(errors);
            validateProductionCors(errors);
            validateOptionalProviders(errors);
        }

        if (!errors.isEmpty()) {
            String message = "Startup configuration validation failed: " + String.join("; ", errors)
                    + ". Refusing to start with missing, weak, or insecure configuration.";
            log.error(message);
            throw new IllegalStateException(message);
        }
    }

    private void validateProductionSecrets(List<String> errors, String jwtSecret, String dbPassword) {
        if (isBlank(jwtSecret)) {
            errors.add("JWT_SECRET is required in production");
        } else if (isInsecureJwtSecret(jwtSecret)) {
            errors.add("JWT_SECRET is too weak or uses a development placeholder in production");
        }

        if (!isBlank(dbPassword) && isInsecureDbPassword(dbPassword)) {
            errors.add("DB_PASSWORD uses a development or template placeholder in production");
        }

        String firebaseProjectId = firstNonBlank(property("app.firebase.project-id"), property("FIREBASE_PROJECT_ID"));
        if (isBlank(firebaseProjectId) || isPlaceholderValue(firebaseProjectId)) {
            errors.add("FIREBASE_PROJECT_ID must be configured in production");
        }
    }

    private void validateProductionDatabase(List<String> errors) {
        String explicitUrl = firstNonBlank(property("DB_URL"), property("SPRING_DATASOURCE_URL"));
        String dbHost = property("DB_HOST");
        String dbUser = firstNonBlank(property("DB_USERNAME"), property("SPRING_DATASOURCE_USERNAME"));
        String datasourceUrl = property("spring.datasource.url");

        if (isBlank(explicitUrl) && isBlank(dbHost)) {
            errors.add("DB_URL or DB_HOST must be explicitly configured in production");
        } else {
            String candidateUrl = !isBlank(explicitUrl) ? explicitUrl : datasourceUrl;
            if (!isBlank(candidateUrl) && isLocalHostReference(candidateUrl)) {
                errors.add("Database URL must not target localhost/127.0.0.1 in production");
            } else if (!isBlank(dbHost) && isLocalHostReference(dbHost)) {
                errors.add("DB_HOST must not target localhost/127.0.0.1 in production");
            }
        }

        if (isBlank(explicitUrl) && isBlank(dbUser)) {
            errors.add("DB_USERNAME (or SPRING_DATASOURCE_USERNAME) must be configured when DB_URL is not used");
        }
    }

    private void validateProductionCors(List<String> errors) {
        String originsRaw = firstNonBlank(property("app.cors.allowed-origins"), property("CORS_ALLOWED_ORIGINS"));
        if (isBlank(originsRaw)) {
            errors.add("CORS allowed origins must be configured in production");
        } else {
            String[] origins = originsRaw.split(",");
            boolean hasValidOrigin = false;
            for (String raw : origins) {
                String origin = raw == null ? "" : raw.trim().toLowerCase();
                if (origin.isEmpty()) {
                    continue;
                }
                hasValidOrigin = true;
                if (origin.contains("*")) {
                    errors.add("Production CORS origins must not contain wildcards");
                }
                if (isLocalHostReference(origin)) {
                    errors.add("Production CORS origins must not include localhost or 127.0.0.1");
                }
                if (!origin.startsWith("https://")) {
                    errors.add("Production CORS origins must use HTTPS");
                }
            }
            if (!hasValidOrigin) {
                errors.add("At least one approved HTTPS CORS origin is required in production");
            }
        }

        String patternsRaw = firstNonBlank(property("app.cors.allowed-origin-patterns"),
                property("CORS_ALLOWED_ORIGIN_PATTERNS"));
        if (!isBlank(patternsRaw)) {
            String normalized = patternsRaw.toLowerCase();
            if (normalized.contains("*") || isLocalHostReference(normalized)) {
                errors.add("Production CORS origin patterns must not permit wildcards or localhost");
            }
        }
    }

    private void validateOptionalProviders(List<String> errors) {
        String mailRequired = property("app.mail.required");
        String mailHost = property("spring.mail.host");
        String mailUser = firstNonBlank(property("spring.mail.username"), property("MAIL_USERNAME"));
        String mailPass = firstNonBlank(property("spring.mail.password"), property("MAIL_PASSWORD"));
        boolean mailPartial = !isBlank(mailUser) ^ !isBlank(mailPass);
        if ("true".equalsIgnoreCase(mailRequired) && (isBlank(mailHost) || isBlank(mailUser) || isBlank(mailPass))) {
            errors.add("Email provider credentials (MAIL_HOST, MAIL_USERNAME, MAIL_PASSWORD) are required when app.mail.required=true");
        } else if (mailPartial) {
            errors.add("Incomplete SMTP configuration: both MAIL_USERNAME and MAIL_PASSWORD must be provided together");
        }

        String twilioRequired = property("app.twilio.required");
        String twilioSid = firstNonBlank(property("app.twilio.account-sid"), property("TWILIO_ACCOUNT_SID"));
        String twilioToken = firstNonBlank(property("app.twilio.auth-token"), property("TWILIO_AUTH_TOKEN"));
        String twilioPhone = firstNonBlank(property("app.twilio.phone-number"), property("TWILIO_PHONE_NUMBER"));
        int twilioCount = (isBlank(twilioSid) ? 0 : 1) + (isBlank(twilioToken) ? 0 : 1) + (isBlank(twilioPhone) ? 0 : 1);
        boolean smsProviderEnabled = "true".equalsIgnoreCase(twilioRequired) || twilioCount > 0;
        if ("true".equalsIgnoreCase(twilioRequired) && twilioCount < 3) {
            errors.add("Twilio credentials (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_PHONE_NUMBER) are required when app.twilio.required=true");
        } else if (twilioCount > 0 && twilioCount < 3) {
            errors.add("Incomplete Twilio configuration: TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_PHONE_NUMBER must all be provided together");
        }

        String otpHashSecret = firstNonBlank(property("app.otp.hash-secret"), property("OTP_HASH_SECRET"));
        if (smsProviderEnabled && isBlank(otpHashSecret)) {
            errors.add("OTP_HASH_SECRET must be configured when an SMS provider is enabled");
        } else if (!isBlank(otpHashSecret)) {
            if (otpHashSecret.trim().getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
                errors.add("OTP_HASH_SECRET must be at least " + MIN_JWT_SECRET_BYTES + " UTF-8 bytes");
            } else if (isInsecureJwtSecret(otpHashSecret)) {
                errors.add("OTP_HASH_SECRET is too weak or uses a development placeholder in production");
            }
        }

        String outboxEncSecret = firstNonBlank(property("app.otp.outbox-encryption-secret"), property("OTP_OUTBOX_ENCRYPTION_SECRET"));
        if (!isBlank(outboxEncSecret)) {
            if (outboxEncSecret.trim().getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
                errors.add("OTP_OUTBOX_ENCRYPTION_SECRET must be at least " + MIN_JWT_SECRET_BYTES + " UTF-8 bytes");
            } else if (isInsecureJwtSecret(outboxEncSecret)) {
                errors.add("OTP_OUTBOX_ENCRYPTION_SECRET is too weak or uses a development placeholder in production");
            }
        }

        String dailySmsLimitRaw = firstNonBlank(property("app.otp.daily-sms-limit"), property("OTP_DAILY_SMS_LIMIT"));
        if (!isBlank(dailySmsLimitRaw)) {
            try {
                int parsedDailyLimit = Integer.parseInt(dailySmsLimitRaw.trim());
                if (parsedDailyLimit < 0) {
                    errors.add("OTP_DAILY_SMS_LIMIT must be a non-negative integer");
                }
            } catch (NumberFormatException ex) {
                errors.add("OTP_DAILY_SMS_LIMIT must be a valid integer");
            }
        }
    }

    private boolean isInsecureJwtSecret(String secret) {
        String trimmed = secret.trim();
        if (trimmed.getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES) {
            return true;
        }
        if (isPlaceholderValue(trimmed)) {
            return true;
        }
        Set<Character> uniqueChars = new HashSet<>();
        for (int i = 0; i < trimmed.length(); i++) {
            uniqueChars.add(trimmed.charAt(i));
        }
        return uniqueChars.size() < MIN_JWT_DISTINCT_CHARS;
    }

    private boolean isInsecureDbPassword(String password) {
        String lower = password.trim().toLowerCase();
        return lower.equals("placementpass")
                || lower.equals("rootpass")
                || lower.equals("test")
                || lower.equals("password")
                || lower.contains("change_me")
                || lower.contains("change-me");
    }

    private boolean isPlaceholderValue(String value) {
        String lower = value.trim().toLowerCase();
        return lower.contains("dev-only")
                || lower.contains("insecure-secret")
                || lower.contains("change-me")
                || lower.contains("change_me")
                || lower.contains("demo-project")
                || lower.contains("your-project-id")
                || lower.contains("your-firebase-project-id")
                || lower.contains("placeholder");
    }

    private boolean isLocalHostReference(String value) {
        String lower = value.toLowerCase();
        return lower.contains("localhost") || lower.contains("127.0.0.1");
    }

    private String property(String key) {
        try {
            return environment.getProperty(key);
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean profilesContain(String profileName) {
        if (environment.getActiveProfiles() == null) {
            return false;
        }
        for (String p : environment.getActiveProfiles()) {
            if (p != null && p.equalsIgnoreCase(profileName)) {
                return true;
            }
        }
        return false;
    }

    private static String firstNonBlank(String... values) {
        for (String val : values) {
            if (!isBlank(val)) {
                return val;
            }
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
