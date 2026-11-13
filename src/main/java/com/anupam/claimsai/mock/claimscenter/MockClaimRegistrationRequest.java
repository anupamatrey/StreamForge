package com.anupam.claimsai.mock.claimscenter;

import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.LineOfBusiness;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MockClaimRegistrationRequest(
        @NotNull UUID workbenchClaimId,
        @NotNull UUID reportId,
        @Min(1) int reportVersion,
        @NotBlank String idempotencyKey,
        @NotBlank String policyNumber,
        @NotBlank String customerReference,
        String lossDetails,
        @NotNull LineOfBusiness businessLine,
        String reportNarrative,
        Map<String, Object> relevantFindings,
        Map<String, Object> documentSummaries,
        Map<String, Object> supportingDocumentReferences,
        Map<String, Object> approvedReport) {
}
