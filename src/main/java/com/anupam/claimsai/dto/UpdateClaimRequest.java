package com.anupam.claimsai.dto;

import java.time.Instant;

import jakarta.validation.constraints.Size;

/** Partial update: null fields are left unchanged. */
public record UpdateClaimRequest(
        Instant lossDate,
        @Size(max = 500) String lossLocation,
        @Size(max = 5000) String lossDescription,
        @Size(max = 200) String reportedBy) {
}
