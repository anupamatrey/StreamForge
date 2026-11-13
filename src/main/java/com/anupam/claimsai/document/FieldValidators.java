package com.anupam.claimsai.document;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.anupam.claimsai.entity.FieldValidationStatus;
import com.anupam.claimsai.util.VinValidator;
import org.springframework.stereotype.Component;

/** Code-based validation and normalization; the model never decides whether a value is valid. */
@Component
public class FieldValidators {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("M/d/uuuu", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("M-d-uuuu", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH));

    public record Validated(FieldValidationStatus status, String normalizedValue) {
    }

    public Validated validate(String fieldName, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return new Validated(FieldValidationStatus.MISSING, null);
        }
        String value = rawValue.strip();
        if (DocumentFields.isDate(fieldName)) {
            return normalizeDate(value)
                    .map(d -> new Validated(FieldValidationStatus.VALID, d.toString()))
                    .orElse(new Validated(FieldValidationStatus.INVALID, null));
        }
        if (DocumentFields.isAmount(fieldName)) {
            return normalizeAmount(value)
                    .map(a -> new Validated(FieldValidationStatus.VALID, a.toPlainString()))
                    .orElse(new Validated(FieldValidationStatus.INVALID, null));
        }
        if (DocumentFields.VIN.equals(fieldName)) {
            String vin = value.toUpperCase(Locale.ROOT).replaceAll("\\s", "");
            return VinValidator.isValid(vin)
                    ? new Validated(FieldValidationStatus.VALID, vin)
                    : new Validated(FieldValidationStatus.INVALID, null);
        }
        return new Validated(FieldValidationStatus.VALID, value);
    }

    public Optional<LocalDate> normalizeDate(String value) {
        String cleaned = value.strip().replaceAll("(?<=\\d)(st|nd|rd|th)\\b", "");
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return Optional.of(LocalDate.parse(cleaned, format));
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        return Optional.empty();
    }

    public Optional<BigDecimal> normalizeAmount(String value) {
        String cleaned = value.replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty() || cleaned.equals("-") || cleaned.equals(".")) {
            return Optional.empty();
        }
        try {
            BigDecimal amount = new BigDecimal(cleaned);
            return amount.signum() < 0 ? Optional.empty() : Optional.of(amount.setScale(2, java.math.RoundingMode.HALF_UP));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
