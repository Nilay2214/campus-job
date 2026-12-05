package com.placement.exception;

import org.springframework.security.authentication.BadCredentialsException;

/**
 * Specialized {@link BadCredentialsException} for OTP verification failures so safe OTP-specific
 * error messages can be surfaced while preserving Spring Security exception hierarchy.
 */
public class InvalidOtpException extends BadCredentialsException {

    public InvalidOtpException(String message) {
        super(message);
    }
}
