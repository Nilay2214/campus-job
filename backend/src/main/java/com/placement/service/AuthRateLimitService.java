package com.placement.service;

import com.placement.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Bounded, auto-expiring rate limiter for security-sensitive authentication endpoints
 * (login, registration, forgot-password, reset-password, OTP request, OTP verify).
 *
 * <p>Uses a strict {@code maxEntries} bound and periodic cleanup to prevent unbounded
 * memory growth (avoiding OOM under spoofed/randomized key floods) without requiring Redis.</p>
 */
@Service
public class AuthRateLimitService {

    private final int loginIpMaxRequests;
    private final long loginIpWindowMillis;

    private final int firebaseIpMaxRequests;
    private final long firebaseIpWindowMillis;

    private final int registerIpMaxRequests;
    private final long registerIpWindowMillis;

    private final int forgotPasswordIpMaxRequests;
    private final int forgotPasswordEmailMaxRequests;
    private final long forgotPasswordWindowMillis;

    private final int resetPasswordIpMaxRequests;
    private final long resetPasswordWindowMillis;

    private final int otpRequestIpMaxRequests;
    private final long otpRequestIpWindowMillis;

    private final int otpVerifyIpMaxRequests;
    private final int otpVerifyPhoneMaxRequests;
    private final long otpVerifyWindowMillis;

    private final int maxEntries;
    private final Map<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitService(
            int loginIpMaxRequests,
            long loginIpWindowMinutes,
            int registerIpMaxRequests,
            long registerIpWindowMinutes,
            int forgotPasswordIpMaxRequests,
            int forgotPasswordEmailMaxRequests,
            long forgotPasswordWindowMinutes,
            int resetPasswordIpMaxRequests,
            long resetPasswordWindowMinutes,
            int otpRequestIpMaxRequests,
            long otpRequestIpWindowMinutes,
            int otpVerifyIpMaxRequests,
            int otpVerifyPhoneMaxRequests,
            long otpVerifyWindowMinutes,
            int maxEntries) {
        this(loginIpMaxRequests, loginIpWindowMinutes, 20, 15,
                registerIpMaxRequests, registerIpWindowMinutes,
                forgotPasswordIpMaxRequests, forgotPasswordEmailMaxRequests, forgotPasswordWindowMinutes,
                resetPasswordIpMaxRequests, resetPasswordWindowMinutes,
                otpRequestIpMaxRequests, otpRequestIpWindowMinutes,
                otpVerifyIpMaxRequests, otpVerifyPhoneMaxRequests, otpVerifyWindowMinutes,
                maxEntries);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AuthRateLimitService(
            @Value("${app.rate-limit.login.ip-max-attempts:20}") int loginIpMaxRequests,
            @Value("${app.rate-limit.login.ip-window-minutes:15}") long loginIpWindowMinutes,
            @Value("${app.rate-limit.firebase.ip-max-attempts:20}") int firebaseIpMaxRequests,
            @Value("${app.rate-limit.firebase.ip-window-minutes:15}") long firebaseIpWindowMinutes,
            @Value("${app.rate-limit.register.ip-max-requests:10}") int registerIpMaxRequests,
            @Value("${app.rate-limit.register.ip-window-minutes:60}") long registerIpWindowMinutes,
            @Value("${app.rate-limit.forgot-password.ip-max-requests:5}") int forgotPasswordIpMaxRequests,
            @Value("${app.rate-limit.forgot-password.email-max-requests:3}") int forgotPasswordEmailMaxRequests,
            @Value("${app.rate-limit.forgot-password.window-minutes:15}") long forgotPasswordWindowMinutes,
            @Value("${app.rate-limit.reset-password.ip-max-attempts:10}") int resetPasswordIpMaxRequests,
            @Value("${app.rate-limit.reset-password.window-minutes:15}") long resetPasswordWindowMinutes,
            @Value("${app.rate-limit.otp-request.ip-max-requests:10}") int otpRequestIpMaxRequests,
            @Value("${app.rate-limit.otp-request.ip-window-minutes:60}") long otpRequestIpWindowMinutes,
            @Value("${app.rate-limit.otp-verify.ip-max-attempts:15}") int otpVerifyIpMaxRequests,
            @Value("${app.rate-limit.otp-verify.phone-max-attempts:10}") int otpVerifyPhoneMaxRequests,
            @Value("${app.rate-limit.otp-verify.window-minutes:15}") long otpVerifyWindowMinutes,
            @Value("${app.rate-limit.max-cache-entries:10000}") int maxEntries) {
        this.loginIpMaxRequests = loginIpMaxRequests;
        this.loginIpWindowMillis = TimeUnit.MINUTES.toMillis(loginIpWindowMinutes);
        this.firebaseIpMaxRequests = firebaseIpMaxRequests;
        this.firebaseIpWindowMillis = TimeUnit.MINUTES.toMillis(firebaseIpWindowMinutes);
        this.registerIpMaxRequests = registerIpMaxRequests;
        this.registerIpWindowMillis = TimeUnit.MINUTES.toMillis(registerIpWindowMinutes);
        this.forgotPasswordIpMaxRequests = forgotPasswordIpMaxRequests;
        this.forgotPasswordEmailMaxRequests = forgotPasswordEmailMaxRequests;
        this.forgotPasswordWindowMillis = TimeUnit.MINUTES.toMillis(forgotPasswordWindowMinutes);
        this.resetPasswordIpMaxRequests = resetPasswordIpMaxRequests;
        this.resetPasswordWindowMillis = TimeUnit.MINUTES.toMillis(resetPasswordWindowMinutes);
        this.otpRequestIpMaxRequests = otpRequestIpMaxRequests;
        this.otpRequestIpWindowMillis = TimeUnit.MINUTES.toMillis(otpRequestIpWindowMinutes);
        this.otpVerifyIpMaxRequests = otpVerifyIpMaxRequests;
        this.otpVerifyPhoneMaxRequests = otpVerifyPhoneMaxRequests;
        this.otpVerifyWindowMillis = TimeUnit.MINUTES.toMillis(otpVerifyWindowMinutes);
        this.maxEntries = Math.max(100, maxEntries);
    }

    public void checkLoginIpLimit(String clientIp) {
        consumeOrThrow("login:ip:" + normalizeKey(clientIp), loginIpMaxRequests, loginIpWindowMillis,
                "Too many login attempts from this network. Please try again later.");
    }

    public void checkFirebaseLoginIpLimit(String clientIp) {
        consumeOrThrow("firebase:ip:" + normalizeKey(clientIp), firebaseIpMaxRequests, firebaseIpWindowMillis,
                "Too many Google sign-in attempts from this network. Please try again later.");
    }

    public void checkRegistrationIpLimit(String clientIp) {
        consumeOrThrow("register:ip:" + normalizeKey(clientIp), registerIpMaxRequests, registerIpWindowMillis,
                "Too many registration attempts from this network. Please try again later.");
    }

    public void checkForgotPasswordLimit(String clientIp, String email) {
        consumeOrThrow("forgot:ip:" + normalizeKey(clientIp), forgotPasswordIpMaxRequests, forgotPasswordWindowMillis,
                "Too many password reset requests. Please try again later.");
        String normalizedEmail = normalizeKey(email);
        if (!normalizedEmail.isEmpty()) {
            consumeOrThrow("forgot:email:" + normalizedEmail, forgotPasswordEmailMaxRequests, forgotPasswordWindowMillis,
                    "Too many password reset requests. Please try again later.");
        }
    }

    public void checkResetPasswordIpLimit(String clientIp) {
        consumeOrThrow("reset:ip:" + normalizeKey(clientIp), resetPasswordIpMaxRequests, resetPasswordWindowMillis,
                "Too many password reset attempts. Please try again later.");
    }

    public void checkOtpRequestIpLimit(String clientIp) {
        consumeOrThrow("otp-req:ip:" + normalizeKey(clientIp), otpRequestIpMaxRequests, otpRequestIpWindowMillis,
                "Too many OTP requests from this network. Please try again later.");
    }

    public void checkOtpVerifyLimit(String clientIp, String normalizedPhone) {
        consumeOrThrow("otp-ver:ip:" + normalizeKey(clientIp), otpVerifyIpMaxRequests, otpVerifyWindowMillis,
                "Too many OTP verification attempts from this network. Please try again later.");
        String phone = normalizeKey(normalizedPhone);
        if (!phone.isEmpty()) {
            consumeOrThrow("otp-ver:phone:" + phone, otpVerifyPhoneMaxRequests, otpVerifyWindowMillis,
                    "Too many OTP verification attempts for this mobile number. Please try again later.");
        }
    }

    public void consumeOrThrow(String key, int limit, long windowMillis, String message) {
        if (limit <= 0 || windowMillis <= 0) {
            return;
        }
        long now = Instant.now().toEpochMilli();
        ensureCapacity(now);
        WindowBucket bucket = buckets.computeIfAbsent(key, k -> new WindowBucket(now, windowMillis));
        synchronized (bucket) {
            if (bucket.expiresAt <= now) {
                bucket.count = 0;
                bucket.expiresAt = now + windowMillis;
            }
            if (bucket.count >= limit) {
                long retryAfterSeconds = Math.max(1L, (bucket.expiresAt - now + 999L) / 1000L);
                throw new RateLimitExceededException(message, retryAfterSeconds);
            }
            bucket.count += 1;
        }
    }

    @Scheduled(fixedDelayString = "${app.rate-limit.cleanup-interval-ms:300000}")
    public void purgeExpired() {
        long now = Instant.now().toEpochMilli();
        buckets.entrySet().removeIf(e -> e.getValue().expiresAt <= now);
    }

    public void resetAll() {
        buckets.clear();
    }

    int getTrackedBucketCount() {
        return buckets.size();
    }

    private void ensureCapacity(long now) {
        if (buckets.size() < maxEntries) {
            return;
        }
        Iterator<Map.Entry<String, WindowBucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAt <= now) {
                it.remove();
            }
        }
        if (buckets.size() >= maxEntries) {
            String oldestKey = null;
            long oldestExpiry = Long.MAX_VALUE;
            for (Map.Entry<String, WindowBucket> entry : buckets.entrySet()) {
                long exp = entry.getValue().expiresAt;
                if (exp < oldestExpiry) {
                    oldestExpiry = exp;
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey != null) {
                buckets.remove(oldestKey);
            }
        }
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }

    private static final class WindowBucket {
        int count;
        long expiresAt;

        WindowBucket(long now, long windowMillis) {
            this.expiresAt = now + windowMillis;
        }
    }
}
