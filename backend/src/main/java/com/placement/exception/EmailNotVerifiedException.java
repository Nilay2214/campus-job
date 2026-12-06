package com.placement.exception;

/**
 * Thrown during password login when an account exists with valid credentials
 * but has not yet completed mandatory email verification.
 */
public class EmailNotVerifiedException extends RuntimeException {
    public EmailNotVerifiedException(String message) {
        super(message);
    }
}
