package com.anupam.claimsai.pipeline;

import com.anupam.claimsai.entity.FileStatus;

/** Outcome of a stage; {@code reason} is shown to the customer/adjuster for non-PROCESSED results. */
public record StageResult(FileStatus status, String reason) {

    public static StageResult processed() {
        return new StageResult(FileStatus.PROCESSED, null);
    }

    public static StageResult needsReview(String reason) {
        return new StageResult(FileStatus.NEEDS_REVIEW, reason);
    }

    public static StageResult rejected(String reason) {
        return new StageResult(FileStatus.REJECTED, reason);
    }
}
