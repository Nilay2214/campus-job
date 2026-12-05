package com.placement.exception;

/**
 * Thrown when an external delivery provider (SMTP email or SMS gateway) is unavailable
 * in production and cannot safely deliver security-sensitive messages.
 */
public class ServiceUnavailableException extends IllegalStateException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
