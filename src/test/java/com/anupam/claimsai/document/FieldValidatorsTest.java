package com.anupam.claimsai.document;

import static org.assertj.core.api.Assertions.assertThat;

import com.anupam.claimsai.entity.FieldValidationStatus;
import org.junit.jupiter.api.Test;

class FieldValidatorsTest {

    private final FieldValidators validators = new FieldValidators();

    @Test
    void normalizesDatesFromCommonFormats() {
        assertThat(validators.validate("incident_date", "03/15/2026").normalizedValue()).isEqualTo("2026-03-15");
        assertThat(validators.validate("incident_date", "March 5th, 2026").normalizedValue()).isEqualTo("2026-03-05");
        assertThat(validators.validate("estimate_date", "2026-01-31").normalizedValue()).isEqualTo("2026-01-31");
        assertThat(validators.validate("expiry_date", "7 Jul 2027").normalizedValue()).isEqualTo("2027-07-07");
    }

    @Test
    void rejectsImpossibleOrUnparseableDates() {
        assertThat(validators.validate("incident_date", "13/45/2026").status()).isEqualTo(FieldValidationStatus.INVALID);
        assertThat(validators.validate("incident_date", "last tuesday").status())
                .isEqualTo(FieldValidationStatus.INVALID);
    }

    @Test
    void normalizesAmounts() {
        assertThat(validators.validate("total_amount", "$1,234.5").normalizedValue()).isEqualTo("1234.50");
        assertThat(validators.validate("total_amount", "abc").status()).isEqualTo(FieldValidationStatus.INVALID);
        assertThat(validators.validate("total_amount", "-5").status()).isEqualTo(FieldValidationStatus.INVALID);
    }

    @Test
    void validatesVinCheckDigit() {
        assertThat(validators.validate("vin", "1m8gdm9axkp042788").status()).isEqualTo(FieldValidationStatus.VALID);
        assertThat(validators.validate("vin", "1M8GDM9A1KP042788").status()).isEqualTo(FieldValidationStatus.INVALID);
    }

    @Test
    void blankValueIsMissing() {
        assertThat(validators.validate("location", "  ").status()).isEqualTo(FieldValidationStatus.MISSING);
        assertThat(validators.validate("location", null).status()).isEqualTo(FieldValidationStatus.MISSING);
        assertThat(validators.validate("location", "Main St").status()).isEqualTo(FieldValidationStatus.VALID);
    }
}
