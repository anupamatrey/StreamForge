package com.anupam.claimsai.dto;

import java.time.Instant;
import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.LineOfBusiness;

public record ClaimResponse(UUID id, String claimNumber, String policyNumber, LineOfBusiness lineOfBusiness,
                            Instant lossDate, String lossLocation, String lossDescription, String reportedBy,
                            ClaimStatus status, String externalClaimId, Instant createdAt, Instant updatedAt) {

    public static ClaimResponse from(Claim c) {
        return new ClaimResponse(c.getId(), c.getClaimNumber(), c.getPolicyNumber(), c.getLineOfBusiness(),
                c.getLossDate(), c.getLossLocation(), c.getLossDescription(), c.getReportedBy(), c.getStatus(),
                c.getExternalClaimId(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
