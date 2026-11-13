package com.anupam.claimsai.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.TriageCategory;

public record ClaimReportResponse(UUID id, UUID claimId, int version, ReportStatus status, String narrative,
                                  Map<String, Object> reportJson, BigDecimal overallConfidence,
                                  TriageCategory triageCategory, BigDecimal estimatedCostMin,
                                  BigDecimal estimatedCostMax, Boolean totalLossLikely, Instant createdAt) {

    public static ClaimReportResponse from(ClaimReport r) {
        return new ClaimReportResponse(r.getId(), r.getClaimId(), r.getVersion(), r.getStatus(), r.getNarrative(),
                r.getReportJson(), r.getOverallConfidence(), r.getTriageCategory(), r.getEstimatedCostMin(),
                r.getEstimatedCostMax(), r.getTotalLossLikely(), r.getCreatedAt());
    }
}
