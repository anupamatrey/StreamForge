package com.anupam.claimsai.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VinValidatorTest {

    @Test
    void acceptsValidVins() {
        assertTrue(VinValidator.isValid("1M8GDM9AXKP042788"));
        assertTrue(VinValidator.isValid("11111111111111111"));
        assertTrue(VinValidator.isValid("1m8gdm9axkp042788"));
    }

    @Test
    void rejectsBadCheckDigit() {
        assertFalse(VinValidator.isValid("1M8GDM9A1KP042788"));
        assertFalse(VinValidator.isValid("1M8GDM9AXKP042789"));
    }

    @Test
    void rejectsWrongLengthNullAndForbiddenLetters() {
        assertFalse(VinValidator.isValid(null));
        assertFalse(VinValidator.isValid(""));
        assertFalse(VinValidator.isValid("1M8GDM9AXKP04278"));
        assertFalse(VinValidator.isValid("1M8GDM9AXKP0427888"));
        assertFalse(VinValidator.isValid("1M8GDM9AXKO042788"));
    }
}
