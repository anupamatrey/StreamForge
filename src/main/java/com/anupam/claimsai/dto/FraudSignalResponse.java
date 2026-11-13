package com.anupam.claimsai.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.FraudSignal;
import com.anupam.claimsai.entity.FraudSignalType;

public record FraudSignalResponse(UUID id, UUID claimId, UUID fileId, FraudSignalType signalType, BigDecimal score,
                                  Map<String, Object> details, Instant createdAt) {

    public static FraudSignalResponse from(FraudSignal s) {
        return new FraudSignalResponse(s.getId(), s.getClaimId(), s.getFileId(), s.getSignalType(), s.getScore(),
                s.getDetails(), s.getCreatedAt());
    }
}
