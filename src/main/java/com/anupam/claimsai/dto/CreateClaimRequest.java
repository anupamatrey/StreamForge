package com.anupam.claimsai.dto;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateClaimRequest(
        @NotBlank @Size(max = 100) String policyNumber,
        Instant lossDate,
        @Size(max = 500) String lossLocation,
        @Size(max = 5000) String lossDescription,
        @Size(max = 200) String reportedBy) {
}
