package com.bahrdar_university.incident_reporting_system.business.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Validates that an optional or required phone string contains only allowed characters
 * (digits, spaces, +, -, parentheses) and between 7 and 12 digits inclusive.
 */
@Documented
@Constraint(validatedBy = PhoneValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPhone {

    String message() default "Enter a valid phone number (7-12 digits; digits, spaces, +, -, () only).";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
