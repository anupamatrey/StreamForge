package com.anupam.claimsai.pipeline;

import java.util.List;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Safety net in case {@link FileProcessingService}'s inline finalization check was missed (e.g. an app restart
 * between a file's terminal transition and finalization). Periodically re-checks PROCESSING claims whose files are
 * all terminal and finalizes them.
 */
@Component
public class ClaimFinalizationSweep {

    private static final Logger log = LoggerFactory.getLogger(ClaimFinalizationSweep.class);
    private static final java.util.Set<FileStatus> PENDING = java.util.EnumSet.of(FileStatus.UPLOADED,
            FileStatus.QUEUED, FileStatus.PROCESSING);

    private final ClaimRepository claims;
    private final ClaimFileRepository files;
    private final ReportGenerationService reportGenerationService;

    public ClaimFinalizationSweep(ClaimRepository claims, ClaimFileRepository files,
                                  ReportGenerationService reportGenerationService) {
        this.claims = claims;
        this.files = files;
        this.reportGenerationService = reportGenerationService;
    }

    @Scheduled(fixedDelayString = "${claims.report.sweep-interval-seconds:60}000")
    public void sweep() {
        List<Claim> processing = claims.findByStatus(ClaimStatus.PROCESSING, PageRequest.of(0, 100)).getContent();
        for (Claim claim : processing) {
            try {
                long total = files.countByClaimId(claim.getId());
                long pending = files.countByClaimIdAndStatusIn(claim.getId(), PENDING);
                if (total > 0 && pending == 0) {
                    log.info("Sweep finalizing claim {} (inline finalization was missed)", claim.getId());
                    reportGenerationService.finalizeClaim(claim.getId());
                }
            } catch (Exception e) {
                log.error("Sweep finalization failed for claim {}", claim.getId(), e);
            }
        }
    }
}
