package com.placement.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class EnvConfigValidatorTest {

    private MockEnvironment validProdEnv() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("DB_PASSWORD", "Str0ng_Prod_Db_Password_987!");
        env.setProperty("DB_URL", "jdbc:mysql://prod-db.internal:3306/campusjobs?useSSL=true");
        env.setProperty("DB_USERNAME", "campus_prod_user");
        env.setProperty("app.jwt.secret", "K8mP2vQ9xR4tZ7wB3nF6yJ1cL5hS8dG0pX2vN4mQ7zR=");
        env.setProperty("app.firebase.project-id", "campus-prod-firebase-id");
        env.setProperty("app.cors.allowed-origins", "https://campus-job-amber.vercel.app");
        env.setProperty("app.cors.allowed-origin-patterns", "");
        return env;
    }

    @Test
    void validProdConfigurationPassesWithoutLoggingSecrets() {
        Logger logger = (Logger) LoggerFactory.getLogger(EnvConfigValidator.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            MockEnvironment env = validProdEnv();
            EnvConfigValidator validator = new EnvConfigValidator(env);
            assertDoesNotThrow(validator::validate);

            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertFalse(logs.contains("K8mP2vQ9xR4tZ7wB3nF6yJ1cL5hS8dG0pX2vN4mQ7zR="));
            assertFalse(logs.contains("Str0ng_Prod_Db_Password_987!"));
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void missingJwtSecretFailsProdStartup() {
        MockEnvironment env = validProdEnv();
        env.setProperty("app.jwt.secret", "");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(env).validate());
        assertTrue(ex.getMessage().contains("JWT_SECRET is required in production"));
    }

    @Test
    void weakOrLowEntropyJwtSecretIsRejectedInProdWithoutLeakingSecret() {
        MockEnvironment shortEnv = validProdEnv();
        String tooShortSecret = "short-secret-123";
        shortEnv.setProperty("app.jwt.secret", tooShortSecret);

        IllegalStateException shortEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(shortEnv).validate());
        assertTrue(shortEx.getMessage().contains("32 UTF-8 bytes"));
        assertFalse(shortEx.getMessage().contains(tooShortSecret));

        MockEnvironment weakEnv = validProdEnv();
        String repeatedSecret = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        weakEnv.setProperty("app.jwt.secret", repeatedSecret);

        IllegalStateException weakEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(weakEnv).validate());
        assertTrue(weakEx.getMessage().contains("too weak"));
        assertFalse(weakEx.getMessage().contains(repeatedSecret));
    }

    @Test
    void missingFirebaseProjectIdFailsProdStartup() {
        MockEnvironment env = validProdEnv();
        env.setProperty("app.firebase.project-id", "");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(env).validate());
        assertTrue(ex.getMessage().contains("FIREBASE_PROJECT_ID must be configured in production"));
    }

    @Test
    void localhostCorsOrWildcardsFailProdStartup() {
        MockEnvironment env = validProdEnv();
        env.setProperty("app.cors.allowed-origins", "https://campus-job-amber.vercel.app,http://localhost:3000");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(env).validate());
        assertTrue(ex.getMessage().contains("localhost"));

        MockEnvironment patternEnv = validProdEnv();
        patternEnv.setProperty("app.cors.allowed-origin-patterns", "https://campus-job-*.vercel.app");

        IllegalStateException patEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(patternEnv).validate());
        assertTrue(patEx.getMessage().contains("wildcards or localhost"));
    }

    @Test
    void localhostDatabaseOrPlaceholderDbPasswordFailsProdStartup() {
        MockEnvironment env = validProdEnv();
        env.setProperty("DB_URL", "");
        env.setProperty("DB_HOST", "127.0.0.1");
        env.setProperty("DB_PASSWORD", "placementpass");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(env).validate());
        assertTrue(ex.getMessage().contains("localhost"));
        assertTrue(ex.getMessage().contains("placeholder"));
    }

    @Test
    void smsProviderEnabledRequiresStrongOtpHashSecretInProdWithoutLeakingSecret() {
        MockEnvironment missingSecretEnv = validProdEnv();
        missingSecretEnv.setProperty("app.twilio.required", "true");
        missingSecretEnv.setProperty("TWILIO_ACCOUNT_SID", "AC_test_sid");
        missingSecretEnv.setProperty("TWILIO_AUTH_TOKEN", "twilio_test_token");
        missingSecretEnv.setProperty("TWILIO_PHONE_NUMBER", "+15551234567");

        IllegalStateException missingEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(missingSecretEnv).validate());
        assertTrue(missingEx.getMessage().contains("OTP_HASH_SECRET"));

        MockEnvironment weakSecretEnv = validProdEnv();
        String weakSecret = "too-short-otp";
        weakSecretEnv.setProperty("app.twilio.required", "true");
        weakSecretEnv.setProperty("TWILIO_ACCOUNT_SID", "AC_test_sid");
        weakSecretEnv.setProperty("TWILIO_AUTH_TOKEN", "twilio_test_token");
        weakSecretEnv.setProperty("TWILIO_PHONE_NUMBER", "+15551234567");
        weakSecretEnv.setProperty("app.otp.hash-secret", weakSecret);

        IllegalStateException weakEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(weakSecretEnv).validate());
        assertTrue(weakEx.getMessage().contains("OTP_HASH_SECRET"));
        assertFalse(weakEx.getMessage().contains(weakSecret));

        MockEnvironment validSmsEnv = validProdEnv();
        validSmsEnv.setProperty("app.twilio.required", "true");
        validSmsEnv.setProperty("TWILIO_ACCOUNT_SID", "AC_test_sid");
        validSmsEnv.setProperty("TWILIO_AUTH_TOKEN", "twilio_test_token");
        validSmsEnv.setProperty("TWILIO_PHONE_NUMBER", "+15551234567");
        validSmsEnv.setProperty("app.otp.hash-secret", "M9xQ4wL7pZ2vB8nK1cR6tY3hF5jD0sG2aP4uN7eW9q=");
        assertDoesNotThrow(() -> new EnvConfigValidator(validSmsEnv).validate());
    }

    @Test
    void negativeOrInvalidDailySmsLimitFailsProdStartupWhileZeroIsPermittedToDisableSms() {
        MockEnvironment zeroEnv = validProdEnv();
        zeroEnv.setProperty("app.otp.daily-sms-limit", "0");
        assertDoesNotThrow(() -> new EnvConfigValidator(zeroEnv).validate());

        MockEnvironment negativeEnv = validProdEnv();
        negativeEnv.setProperty("app.otp.daily-sms-limit", "-1");
        IllegalStateException negEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(negativeEnv).validate());
        assertTrue(negEx.getMessage().contains("OTP_DAILY_SMS_LIMIT"));
        assertFalse(negEx.getMessage().contains("-1"));

        MockEnvironment invalidEnv = validProdEnv();
        invalidEnv.setProperty("app.otp.daily-sms-limit", "not-a-number");
        IllegalStateException invalidEx = assertThrows(IllegalStateException.class,
                () -> new EnvConfigValidator(invalidEnv).validate());
        assertTrue(invalidEx.getMessage().contains("OTP_DAILY_SMS_LIMIT"));
    }
}
