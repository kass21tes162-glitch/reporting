package com.bahrdar_university.incident_reporting_system.business.validation;

import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

/**
 * Shared phone number validator enforcing allowed characters and a strict maximum of 12 digits.
 */
public class PhoneValidator implements ConstraintValidator<ValidPhone, String> {

    public static final int MIN_DIGITS = 7;
    public static final int MAX_DIGITS = 12;
    private static final Pattern ALLOWED_CHARS = Pattern.compile("^[0-9+()\\- ]+$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        String error = validate(value);
        if (error == null) {
            return true;
        }
        if (context != null) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(error).addConstraintViolation();
        }
        return false;
    }

    /** Returns null if value is blank or valid; otherwise returns a clear validation error message. */
    public static String validate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 30 || !ALLOWED_CHARS.matcher(trimmed).matches()) {
            return "Phone may contain digits, spaces, +, -, and () only (max 30 characters).";
        }
        int plusIdx = trimmed.indexOf('+');
        if (plusIdx > 0 || (plusIdx == 0 && trimmed.indexOf('+', 1) != -1)) {
            return "Plus sign (+) may only appear at the beginning of a phone number.";
        }
        int digits = countDigits(trimmed);
        if (digits > MAX_DIGITS) {
            return "Phone number must not exceed 12 digits.";
        }
        if (digits < MIN_DIGITS) {
            return "Phone number must contain at least 7 digits.";
        }
        return null;
    }

    /** Throws 400 Bad Request when a non-blank phone number is invalid. */
    public static void validateOrThrow(String value) {
        String error = validate(value);
        if (error != null) {
            throw ApiException.badRequest(error);
        }
    }

    public static int countDigits(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '0' && ch <= '9') {
                count++;
            }
        }
        return count;
    }
}
