package com.anupam.claimsai.mock.payments;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PaymentInitiationRequest(@NotBlank String externalClaimReference,
                                       @NotBlank String customerReference,
                                       @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal amount,
                                       @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
                                       @NotBlank String idempotencyKey) {
}
