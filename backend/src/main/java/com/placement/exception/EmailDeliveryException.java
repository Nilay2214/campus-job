package com.placement.exception;

/**
 * Domain exception representing a categorized email delivery failure.
 */
public class EmailDeliveryException extends RuntimeException {

    public enum FailureReason {
        UNCONFIGURED,
        INVALID_RECIPIENT,
        AUTHENTICATION_FAILED,
        CONNECTION_TIMEOUT,
        MESSAGE_BUILD_ERROR,
        SEND_FAILED
    }

    private final FailureReason reason;

    public EmailDeliveryException(FailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public EmailDeliveryException(FailureReason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public FailureReason getReason() {
        return reason;
    }
}
