package com.anupam.claimsai.service;

import java.util.UUID;
import java.time.Instant;

import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewTaskService {

    private final ReviewTaskRepository tasks;

    public ReviewTaskService(ReviewTaskRepository tasks) {
        this.tasks = tasks;
    }

    public ReviewTask create(UUID claimId, UUID fileId, ReviewTaskType type, String reason) {
        ReviewTask task = new ReviewTask();
        task.setClaimId(claimId);
        task.setFileId(fileId);
        task.setTaskType(type);
        task.setReason(reason);
        return tasks.save(task);
    }

    /** True when the claim already has a non-DONE task of this type (used to avoid duplicate REPORT_APPROVAL tasks). */
    public boolean hasOpenTask(UUID claimId, ReviewTaskType type) {
        return tasks.existsByClaimIdAndTaskTypeAndStatusNot(claimId, type, ReviewTaskStatus.DONE);
    }

    /** Creates a RECONCILIATION task unless one is already open for the claim. Returns true when created. */
    @Transactional
    public boolean flagForReconciliation(UUID claimId, String reason) {
        if (hasOpenTask(claimId, ReviewTaskType.RECONCILIATION)) {
            return false;
        }
        create(claimId, null, ReviewTaskType.RECONCILIATION, reason);
        return true;
    }

    @Transactional
    public void completePreviousTechnicalFailures(UUID fileId) {
        tasks.findByFileIdAndStatusNot(fileId, ReviewTaskStatus.DONE).stream()
                .filter(task -> task.getTaskType() == ReviewTaskType.LOW_CONFIDENCE)
                .filter(task -> task.getReason() != null
                        && (task.getReason().startsWith("AI analysis failed:")
                        || task.getReason().equals("Document classification failed")
                        || task.getReason().equals("Field extraction failed")))
                .forEach(task -> {
                    task.setStatus(ReviewTaskStatus.DONE);
                    task.setCompletedAt(Instant.now());
                    tasks.save(task);
                });
    }
}
