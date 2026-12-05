package com.placement.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Validates that an optional URL field is either null/blank or a well-formed
 * {@code http://} / {@code https://} URL with a non-empty host.
 * Rejects {@code javascript:}, {@code data:}, {@code vbscript:}, control characters, and malformed URLs.
 */
@Documented
@Constraint(validatedBy = SafeHttpUrlValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface SafeHttpUrl {

    String message() default "URL must be a valid http:// or https:// address";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
