package com.anupam.claimsai.pipeline;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Runs on a worker thread; never throws so a bad file cannot kill the pipeline. */
@Service
public class FileProcessingService {

    private static final Logger log = LoggerFactory.getLogger(FileProcessingService.class);
    private static final Set<FileStatus> PENDING = EnumSet.of(FileStatus.UPLOADED, FileStatus.QUEUED,
            FileStatus.PROCESSING);

    private final ClaimFileRepository files;
    private final ClaimRepository claims;
    private final FileStatusService statusService;
    private final ImageStage imageStage;
    private final DocumentStage documentStage;
    private final ReportGenerationService reportGenerationService;
    private final ReviewTaskService reviewTasks;

    public FileProcessingService(ClaimFileRepository files, ClaimRepository claims, FileStatusService statusService,
                                 ImageStage imageStage, DocumentStage documentStage,
                                 ReportGenerationService reportGenerationService, ReviewTaskService reviewTasks) {
        this.files = files;
        this.claims = claims;
        this.statusService = statusService;
        this.imageStage = imageStage;
        this.documentStage = documentStage;
        this.reportGenerationService = reportGenerationService;
        this.reviewTasks = reviewTasks;
    }

    public void process(UUID fileId) {
        UUID claimId = null;
        try {
            ClaimFile file = files.findById(fileId).orElse(null);
            if (file == null || file.getStatus() != FileStatus.QUEUED) {
                log.info("Skipping file {}: not in QUEUED state", fileId);
                return;
            }
            claimId = file.getClaimId();
            statusService.transition(fileId, FileStatus.PROCESSING, null);
            reviewTasks.completePreviousTechnicalFailures(fileId);
            StageResult result = run(file);
            statusService.transition(fileId, result.status(), result.reason());
        } catch (Exception e) {
            log.error("Processing failed for file {}", fileId, e);
            claimId = markFailed(fileId, e);
        }
        if (claimId != null) {
            maybeFinalize(claimId);
        }
    }

    private StageResult run(ClaimFile file) throws Exception {
        if (file.getFileKind() == FileKind.IMAGE) {
            return imageStage.process(file);
        }
        return documentStage.process(file);
    }

    private UUID markFailed(UUID fileId, Exception e) {
        try {
            ClaimFile file = statusService.transition(fileId, FileStatus.FAILED,
                    "Processing error: " + e.getClass().getSimpleName());
            return file.getClaimId();
        } catch (RuntimeException ignored) {
            log.warn("Could not mark file {} as FAILED", fileId);
            return null;
        }
    }

    /** Triggers claim-level finalization once every file on the claim has reached a terminal status. */
    private void maybeFinalize(UUID claimId) {
        try {
            long total = files.countByClaimId(claimId);
            long pending = files.countByClaimIdAndStatusIn(claimId, PENDING);
            if (total == 0 || pending > 0) {
                return;
            }
            Claim claim = claims.findById(claimId).orElse(null);
            if (claim == null || claim.getStatus() != ClaimStatus.PROCESSING) {
                return;
            }
            reportGenerationService.finalizeClaim(claimId);
        } catch (Exception e) {
            log.error("Claim finalization failed for claim {}", claimId, e);
        }
    }
}
