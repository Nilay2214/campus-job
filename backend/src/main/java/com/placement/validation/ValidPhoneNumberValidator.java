package com.placement.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidPhoneNumberValidator implements ConstraintValidator<ValidPhoneNumber, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            // Leave blank checks to @NotBlank so field error messages stay clean.
            return true;
        }
        return PhoneNumberNormalizer.isValid(value);
    }
}
