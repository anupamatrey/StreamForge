package com.anupam.claimsai.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.FindingReviewStatus;
import com.anupam.claimsai.entity.Severity;

public record DamageFindingResponse(UUID id, UUID claimId, UUID fileId, UUID vehicleId, String part, String zone,
                                    DamageType damageType, Severity severity, BigDecimal confidence,
                                    Map<String, Object> bbox, String description, boolean preExistingSuspected,
                                    FindingReviewStatus reviewStatus, Instant createdAt) {

    public static DamageFindingResponse from(DamageFinding f) {
        return new DamageFindingResponse(f.getId(), f.getClaimId(), f.getFileId(), f.getVehicleId(), f.getPart(),
                f.getZone(), f.getDamageType(), f.getSeverity(), f.getConfidence(), f.getBbox(), f.getDescription(),
                f.isPreExistingSuspected(), f.getReviewStatus(), f.getCreatedAt());
    }
}
