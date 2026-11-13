package com.anupam.claimsai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Claim-level finalization: fraud rule thresholds, triage scoring and the finalization safety-net sweep. */
@ConfigurationProperties(prefix = "claims.report")
public record ClaimsReportProperties(int examDateMismatchDays, int duplicateHashDistance, double locationMismatchKm,
                                     double fraudReviewScoreThreshold, double lowConfidenceThreshold,
                                     int sweepIntervalSeconds) {

    public ClaimsReportProperties {
        examDateMismatchDays = examDateMismatchDays <= 0 ? 3 : examDateMismatchDays;
        duplicateHashDistance = duplicateHashDistance < 0 ? 5 : duplicateHashDistance;
        locationMismatchKm = locationMismatchKm <= 0 ? 50 : locationMismatchKm;
        fraudReviewScoreThreshold = fraudReviewScoreThreshold <= 0 ? 0.8 : fraudReviewScoreThreshold;
        lowConfidenceThreshold = lowConfidenceThreshold <= 0 ? 0.7 : lowConfidenceThreshold;
        sweepIntervalSeconds = sweepIntervalSeconds <= 0 ? 60 : sweepIntervalSeconds;
    }
}
