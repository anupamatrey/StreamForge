package com.anupam.claimsai.dto;

import java.time.Instant;
import java.util.UUID;

import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;

public record ReviewTaskResponse(UUID id, UUID claimId, UUID reportId, UUID fileId, ReviewTaskType taskType,
                                 String reason, ReviewTaskStatus status, String assignedTo, Instant createdAt,
                                 Instant completedAt) {

    public static ReviewTaskResponse from(ReviewTask t) {
        return new ReviewTaskResponse(t.getId(), t.getClaimId(), t.getReportId(), t.getFileId(), t.getTaskType(),
                t.getReason(), t.getStatus(), t.getAssignedTo(), t.getCreatedAt(), t.getCompletedAt());
    }
}
