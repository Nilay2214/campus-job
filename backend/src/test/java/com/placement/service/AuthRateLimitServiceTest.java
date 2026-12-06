package com.placement.service;

import com.placement.exception.RateLimitExceededException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuthRateLimitServiceTest {

    @Test
    void enforcesAllEndpointBucketsAndProvidesRetryAfter() {
        AuthRateLimitService service = new AuthRateLimitService(
                2, 15,
                2, 15,
                2, 60,
                2, 2, 15,
                2, 15,
                2, 60,
                2, 2, 15,
                100
        );

        service.checkLoginIpLimit("203.0.113.1");
        service.checkLoginIpLimit("203.0.113.1");
        RateLimitExceededException loginEx = assertThrows(RateLimitExceededException.class,
                () -> service.checkLoginIpLimit("203.0.113.1"));
        assertTrue(loginEx.getRetryAfterSeconds() > 0);

        service.checkFirebaseLoginIpLimit("203.0.113.10");
        service.checkFirebaseLoginIpLimit("203.0.113.10");
        RateLimitExceededException fbEx = assertThrows(RateLimitExceededException.class,
                () -> service.checkFirebaseLoginIpLimit("203.0.113.10"));
        assertTrue(fbEx.getRetryAfterSeconds() > 0);

        service.checkForgotPasswordLimit("203.0.113.2", "u@example.com");
        service.checkForgotPasswordLimit("203.0.113.2", "u@example.com");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkForgotPasswordLimit("203.0.113.2", "other@example.com"));

        service.checkResetPasswordIpLimit("203.0.113.3");
        service.checkResetPasswordIpLimit("203.0.113.3");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkResetPasswordIpLimit("203.0.113.3"));

        service.checkOtpRequestIpLimit("203.0.113.4");
        service.checkOtpRequestIpLimit("203.0.113.4");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkOtpRequestIpLimit("203.0.113.4"));

        service.checkOtpVerifyLimit("203.0.113.5", "+919876543210");
        service.checkOtpVerifyLimit("203.0.113.5", "+919876543210");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkOtpVerifyLimit("203.0.113.6", "+919876543210"));

        service.checkResendVerificationLimit("203.0.113.7", "pending@example.com");
        RateLimitExceededException cooldownEx = assertThrows(RateLimitExceededException.class,
                () -> service.checkResendVerificationLimit("203.0.113.7", "pending@example.com"));
        assertTrue(cooldownEx.getRetryAfterSeconds() > 0);
    }

    @Test
    void enforcesVerificationResendCapsAndInvalidTokenLockout() {
        AuthRateLimitService service = new AuthRateLimitService(
                20, 15, 20, 15,
                10, 60,
                5, 3, 15,
                10, 15,
                10, 60,
                15, 10, 15,
                10, 2, 60, 0,
                10, 2, 15,
                100
        );

        // Cooldown disabled (0s) here to test hourly email limit = 2 cleanly
        service.checkResendVerificationLimit("203.0.113.20", "hourly@example.com");
        service.checkResendVerificationLimit("203.0.113.20", "hourly@example.com");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkResendVerificationLimit("203.0.113.21", "hourly@example.com"));

        service.checkVerifyEmailLimit("203.0.113.30");
        service.recordInvalidVerifyEmailAttempt("203.0.113.30");
        service.checkVerifyEmailLimit("203.0.113.30");
        service.recordInvalidVerifyEmailAttempt("203.0.113.30");
        assertThrows(RateLimitExceededException.class,
                () -> service.checkVerifyEmailLimit("203.0.113.30"));
    }

    @Test
    void enforcesStrictMaxCacheEntriesBound() {
        AuthRateLimitService service = new AuthRateLimitService(
                10, 15, 10, 60, 10, 10, 15, 10, 15, 10, 60, 10, 10, 15, 100
        );

        for (int i = 0; i < 250; i++) {
            service.checkLoginIpLimit("203.0.113." + i);
        }

        assertTrue(service.getTrackedBucketCount() <= 100,
                "Bucket cache size must stay bounded at maxEntries=100");
    }
}
