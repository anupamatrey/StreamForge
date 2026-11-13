package com.anupam.claimsai.mock.claimscenter;

import jakarta.validation.constraints.NotBlank;

public record SettlementRejectionRequest(@NotBlank String reason, @NotBlank String adjusterId) {
}
