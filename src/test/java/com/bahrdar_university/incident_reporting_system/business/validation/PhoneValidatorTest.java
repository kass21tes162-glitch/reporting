package com.bahrdar_university.incident_reporting_system.business.validation;

import com.bahrdar_university.incident_reporting_system.business.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhoneValidatorTest {

    @Test
    void acceptsValidPhoneNumbersUpTo12Digits() {
        assertThat(PhoneValidator.validate(null)).isNull();
        assertThat(PhoneValidator.validate("   ")).isNull();
        assertThat(PhoneValidator.validate("0992741269")).isNull();
        assertThat(PhoneValidator.validate("+251 992 741 269")).isNull();
        assertThat(PhoneValidator.validate("+251-58-220-0001")).isNull();
        assertThat(PhoneValidator.validate("251911223344")).isNull();
    }

    @Test
    void rejectsNumbersExceeding12DigitsOrInvalidFormat() {
        assertThat(PhoneValidator.validate("1234567890123"))
                .isEqualTo("Phone number must not exceed 12 digits.");
        assertThat(PhoneValidator.validate("+251 911 223 3445"))
                .isEqualTo("Phone number must not exceed 12 digits.");
        assertThat(PhoneValidator.validate("123456"))
                .isEqualTo("Phone number must contain at least 7 digits.");
        assertThat(PhoneValidator.validate("0911-abc-123"))
                .contains("digits, spaces, +, -, and () only");
        assertThat(PhoneValidator.validate("0911+223344"))
                .contains("Plus sign (+)");

        assertThatThrownBy(() -> PhoneValidator.validateOrThrow("00251911223344"))
                .isInstanceOf(ApiException.class)
                .hasMessage("Phone number must not exceed 12 digits.");
    }
}
