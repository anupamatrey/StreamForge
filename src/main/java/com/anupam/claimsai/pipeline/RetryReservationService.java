package com.anupam.claimsai.pipeline;

import java.time.Instant;
import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.ImageAnalysisRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RetryReservationService {
    private final ClaimFileRepository files;
    private final ClaimRepository claims;
    private final ClaimReportRepository reports;
    private final ReviewTaskRepository tasks;
    private final DamageFindingRepository findings;
    private final DocumentExtractionRepository extractions;
    private final ExtractedFieldRepository fields;
    private final ImageAnalysisRepository images;

    public RetryReservationService(ClaimFileRepository files, ClaimRepository claims,
                                   ClaimReportRepository reports, ReviewTaskRepository tasks,
                                   DamageFindingRepository findings, DocumentExtractionRepository extractions,
                                   ExtractedFieldRepository fields, ImageAnalysisRepository images) {
        this.files = files;
        this.claims = claims;
        this.reports = reports;
        this.tasks = tasks;
        this.findings = findings;
        this.extractions = extractions;
        this.fields = fields;
        this.images = images;
    }

    @Transactional
    public UUID reserve(UUID fileId) {
        UUID claimId = files.findClaimIdById(fileId)
                .orElseThrow(() -> new NotFoundException("File not found: " + fileId));
        Claim claim = claims.findByIdForUpdate(claimId)
                .orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
        ClaimFile file = files.findByIdForUpdate(fileId)
                .orElseThrow(() -> new NotFoundException("File not found: " + fileId));
        if (!PipelineService.isRetryable(file)) {
            throw new ConflictException("This file is not eligible for AI retry");
        }
        if (claim.getStatus() != ClaimStatus.PROCESSING
                && !ClaimStatusTransitions.canTransition(claim.getStatus(), ClaimStatus.PROCESSING)) {
            throw new ConflictException("AI retry is unavailable for a sent or closed claim");
        }
        var activeReports = reports.findByClaimIdAndStatusNot(claim.getId(), ReportStatus.SUPERSEDED);
        if (activeReports.stream().anyMatch(r -> r.getStatus() == ReportStatus.APPROVED
                || r.getStatus() == ReportStatus.SENT)) {
            throw new ConflictException("AI retry is unavailable after a report has been approved or sent");
        }
        activeReports.forEach(report -> {
            report.setStatus(ReportStatus.SUPERSEDED);
            reports.save(report);
        });
        tasks.findByClaimIdAndTaskTypeAndStatusNot(claim.getId(), ReviewTaskType.REPORT_APPROVAL,
                ReviewTaskStatus.DONE).forEach(task -> {
                    task.setStatus(ReviewTaskStatus.DONE);
                    task.setCompletedAt(Instant.now());
                    tasks.save(task);
                });
        findings.deleteAll(findings.findByFileId(fileId));
        extractions.findByFileId(fileId).ifPresent(extraction -> {
            fields.deleteAll(fields.findByDocumentId(extraction.getId()));
            extractions.delete(extraction);
        });
        images.findById(fileId).ifPresent(images::delete);
        file.setDocType(null);
        file.setDocTypeConfidence(null);
        FileStatusTransitions.assertAllowed(file.getStatus(), FileStatus.QUEUED);
        file.setStatus(FileStatus.QUEUED);
        file.setRejectionReason(null);
        files.save(file);
        claim.setStatus(ClaimStatus.PROCESSING);
        claims.save(claim);
        return claim.getId();
    }
}
