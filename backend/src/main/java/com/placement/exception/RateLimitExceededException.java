package com.placement.exception;

/**
 * Thrown when an authentication, registration, password-reset, or OTP rate limit is exceeded.
 * Mapped to HTTP 429 Too Many Requests with a {@code Retry-After} header.
 */
public class RateLimitExceededException extends IllegalStateException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
