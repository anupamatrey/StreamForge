package com.anupam.claimsai.pipeline;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.service.ClaimService;
import org.springframework.stereotype.Service;

/** Entry point for queuing files; used after upload and by POST /claims/{id}/process. */
@Service
public class PipelineService {

    private static final Set<FileStatus> RETRIGGERABLE = Set.of(FileStatus.UPLOADED, FileStatus.FAILED);

    private final ClaimFileRepository files;
    private final ClaimService claimService;
    private final FileStatusService fileStatus;
    private final ClaimStatusService claimStatus;
    private final QueueService queue;
    private final RetryReservationService retries;

    public PipelineService(ClaimFileRepository files, ClaimService claimService, FileStatusService fileStatus,
                           ClaimStatusService claimStatus, QueueService queue, RetryReservationService retries) {
        this.files = files;
        this.claimService = claimService;
        this.fileStatus = fileStatus;
        this.claimStatus = claimStatus;
        this.queue = queue;
        this.retries = retries;
    }

    /** Queues the file for processing; returns false when the queue was full (file is marked FAILED). */
    public boolean submit(ClaimFile file) {
        claimStatus.transition(file.getClaimId(), ClaimStatus.PROCESSING);
        fileStatus.transition(file.getId(), FileStatus.QUEUED, null);
        try {
            queue.enqueue(file.getId());
            return true;
        } catch (QueueFullException e) {
            fileStatus.transition(file.getId(), FileStatus.FAILED, "Processing queue is full; retry later");
            return false;
        }
    }

    /** Retry a stored file only after a technical failure, never a validation review. */
    public UUID retryFile(UUID fileId) {
        UUID claimId = retries.reserve(fileId);
        try {
            queue.enqueue(fileId);
        } catch (RuntimeException e) {
            fileStatus.transition(fileId, FileStatus.FAILED, "Processing queue could not accept file; retry later");
            throw e;
        }
        return claimId;
    }

    static boolean isRetryable(ClaimFile file) {
        if (file.getStatus() == FileStatus.FAILED) return true;
        if (file.getStatus() != FileStatus.NEEDS_REVIEW || file.getRejectionReason() == null) return false;
        String reason = file.getRejectionReason();
        return reason.startsWith("AI analysis failed:")
                || reason.equals("Document classification failed")
                || reason.equals("Field extraction failed");
    }

    /** Re-queues files (images and documents) that are UPLOADED or FAILED; returns how many were queued. */
    public int triggerClaim(UUID claimId) {
        claimService.getEntity(claimId);
        List<ClaimFile> candidates = files.findByClaimId(claimId).stream()
                .filter(f -> RETRIGGERABLE.contains(f.getStatus()))
                .toList();
        int queued = 0;
        for (ClaimFile file : candidates) {
            if (submit(file)) {
                queued++;
            }
        }
        return queued;
    }
}
