package com.anupam.claimsai.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.dto.ClaimReportResponse;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.pipeline.ClaimStatusService;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final ClaimReportRepository reports;
    private final ReviewTaskRepository reviewTasks;
    private final OutboxEventRepository outboxEvents;
    private final ClaimStatusService claimStatus;
    private final ClaimService claimService;
    private final ClaimRepository claims;
    private final ClaimFileRepository files;

    public ReportService(ClaimReportRepository reports, ReviewTaskRepository reviewTasks,
                         OutboxEventRepository outboxEvents, ClaimStatusService claimStatus,
                         ClaimService claimService, ClaimRepository claims, ClaimFileRepository files) {
        this.reports = reports;
        this.reviewTasks = reviewTasks;
        this.outboxEvents = outboxEvents;
        this.claimStatus = claimStatus;
        this.claimService = claimService;
        this.claims = claims;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public Page<ClaimReportResponse> listForClaim(UUID claimId, Pageable pageable) {
        claimService.getEntity(claimId);
        return reports.findByClaimIdOrderByVersionDesc(claimId, pageable).map(ClaimReportResponse::from);
    }

    @Transactional(readOnly = true)
    public ClaimReportResponse get(UUID reportId) {
        return ClaimReportResponse.from(getEntity(reportId));
    }

    public ClaimReport getEntity(UUID reportId) {
        return reports.findById(reportId).orElseThrow(() -> new NotFoundException("Report not found: " + reportId));
    }

    /** Approves the report, completes its REPORT_APPROVAL task and creates an outbox_event in the same transaction. */
    @Transactional
    public ClaimReportResponse approve(UUID reportId) {
        UUID claimId = reports.findClaimIdById(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found: " + reportId));
        Claim claim = claims.findByIdForUpdate(claimId)
                .orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
        ClaimReport report = getEntity(reportId);
        if (claim.getStatus() == ClaimStatus.PROCESSING) {
            throw new ConflictException("Report cannot be approved while the claim is processing");
        }
        if (report.getStatus() == ReportStatus.APPROVED || report.getStatus() == ReportStatus.SENT) {
            return ClaimReportResponse.from(report);
        }
        if (report.getStatus() != ReportStatus.PENDING_REVIEW) {
            throw new ConflictException("Report " + reportId + " is " + report.getStatus()
                    + " and cannot be approved");
        }
        report.setStatus(ReportStatus.APPROVED);
        reports.save(report);

        reviewTasks.findByClaimIdAndTaskTypeAndStatusNot(report.getClaimId(), ReviewTaskType.REPORT_APPROVAL,
                        ReviewTaskStatus.DONE)
                .forEach(t -> {
                    t.setStatus(ReviewTaskStatus.DONE);
                    t.setCompletedAt(Instant.now());
                    reviewTasks.save(t);
                });

        createOutboxEvent(claim, report);
        if (claim.getStatus() == ClaimStatus.PENDING_REVIEW) {
            claimStatus.transition(claim.getId(), ClaimStatus.REPORT_READY);
        }
        return ClaimReportResponse.from(report);
    }

    private void createOutboxEvent(Claim claim, ClaimReport report) {
        String idempotencyKey = report.getClaimId() + ":v" + report.getVersion();
        if (outboxEvents.findByIdempotencyKey(idempotencyKey).isPresent()) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("claimId", report.getClaimId().toString());
        payload.put("reportId", report.getId().toString());
        payload.put("version", report.getVersion());
        payload.put("idempotencyKey", idempotencyKey);
        payload.put("policyNumber", claim.getPolicyNumber());
        payload.put("customerReference", customerReference(claim));
        payload.put("lossDetails", claim.getLossDescription());
        payload.put("businessLine", claim.getLineOfBusiness().name());
        payload.put("approvedReportVersion", report.getVersion());
        payload.put("reportNarrative", report.getNarrative());
        payload.put("relevantFindings", relevantFindings(report));
        payload.put("documentSummaries", documentSummaries(report));
        payload.put("supportingDocumentReferences", supportingDocumentReferences(report.getClaimId()));
        payload.put("estimatedCostMin", report.getEstimatedCostMin());
        payload.put("estimatedCostMax", report.getEstimatedCostMax());
        payload.put("reportJson", report.getReportJson());
        payload.put("approvedReport", report.getReportJson());

        OutboxEvent event = new OutboxEvent();
        event.setClaimId(report.getClaimId());
        event.setReportId(report.getId());
        event.setEventType("CLAIM_REPORT_APPROVED");
        event.setPayload(payload);
        event.setIdempotencyKey(idempotencyKey);
        event.setStatus(OutboxStatus.PENDING);
        outboxEvents.save(event);
    }

    private static String customerReference(Claim claim) {
        return claim.getReportedBy() == null || claim.getReportedBy().isBlank()
                ? claim.getClaimNumber()
                : claim.getReportedBy();
    }

    private static Map<String, Object> relevantFindings(ClaimReport report) {
        Map<String, Object> findings = new LinkedHashMap<>();
        findings.put("damageFindings", value(report, "damageFindings"));
        findings.put("fraudSignals", value(report, "fraudSignals"));
        findings.put("consistencyIssues", value(report, "consistencyIssues"));
        findings.put("triageCategory", report.getTriageCategory() == null ? null : report.getTriageCategory().name());
        findings.put("totalLossLikely", report.getTotalLossLikely());
        return findings;
    }

    private static Map<String, Object> documentSummaries(ClaimReport report) {
        Map<String, Object> summaries = new LinkedHashMap<>();
        summaries.put("documents", value(report, "documents"));
        summaries.put("extractedFields", value(report, "extractedFields"));
        return summaries;
    }

    private Map<String, Object> supportingDocumentReferences(UUID claimId) {
        Map<String, Object> refs = new LinkedHashMap<>();
        refs.put("files", files.findByClaimId(claimId).stream().map(f -> Map.of(
                "fileId", f.getId().toString(),
                "fileKind", f.getFileKind().name(),
                "docType", f.getDocType() == null ? "UNKNOWN" : f.getDocType().name(),
                "originalFilename", f.getOriginalFilename(),
                "storageKey", f.getStorageKey())).toList());
        return refs;
    }

    private static Object value(ClaimReport report, String key) {
        return report.getReportJson() == null ? null : report.getReportJson().get(key);
    }
}
