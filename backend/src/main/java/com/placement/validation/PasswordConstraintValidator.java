package com.placement.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Bean Validation constraint validator backing {@link ValidPassword}.
 */
public class PasswordConstraintValidator implements ConstraintValidator<ValidPassword, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // Defer null/blank checks to @NotBlank where desired, or reject blank here too.
        if (value == null || value.isBlank()) {
            return false;
        }
        return PasswordPolicy.isValidNewPassword(value);
    }
}
