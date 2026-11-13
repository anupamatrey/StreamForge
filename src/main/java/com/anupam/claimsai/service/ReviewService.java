package com.anupam.claimsai.service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.dto.ReviewActionRequest;
import com.anupam.claimsai.dto.ReviewTaskResponse;
import com.anupam.claimsai.entity.AdjusterFeedback;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FieldReviewStatus;
import com.anupam.claimsai.entity.FindingReviewStatus;
import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.AdjusterFeedbackRepository;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private final ReviewTaskRepository reviewTasks;
    private final DamageFindingRepository findings;
    private final ExtractedFieldRepository fields;
    private final DocumentExtractionRepository documentExtractions;
    private final ClaimFileRepository files;
    private final ClaimReportRepository reports;
    private final AdjusterFeedbackRepository feedback;

    public ReviewService(ReviewTaskRepository reviewTasks, DamageFindingRepository findings,
                         ExtractedFieldRepository fields, DocumentExtractionRepository documentExtractions,
                         ClaimFileRepository files, ClaimReportRepository reports,
                         AdjusterFeedbackRepository feedback) {
        this.reviewTasks = reviewTasks;
        this.findings = findings;
        this.fields = fields;
        this.documentExtractions = documentExtractions;
        this.files = files;
        this.reports = reports;
        this.feedback = feedback;
    }

    @Transactional(readOnly = true)
    public Page<ReviewTaskResponse> listOpen(ReviewTaskStatus status, Pageable pageable) {
        return reviewTasks.findByStatus(status, pageable).map(ReviewTaskResponse::from);
    }

    @Transactional
    public ReviewTaskResponse completeTask(UUID taskId, String assignedTo) {
        ReviewTask task = reviewTasks.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Review task not found: " + taskId));
        if (task.getStatus() == ReviewTaskStatus.DONE) {
            return ReviewTaskResponse.from(task);
        }
        if (assignedTo != null && !assignedTo.isBlank()) {
            task.setAssignedTo(assignedTo);
        }
        task.setStatus(ReviewTaskStatus.DONE);
        task.setCompletedAt(Instant.now());
        return ReviewTaskResponse.from(reviewTasks.save(task));
    }

    /** Records adjuster feedback on a damage finding and updates its review status. */
    @Transactional
    public void reviewFinding(UUID findingId, ReviewActionRequest request) {
        DamageFinding finding = findings.findById(findingId)
                .orElseThrow(() -> new NotFoundException("Finding not found: " + findingId));
        Map<String, Object> original = Map.of(
                "part", finding.getPart(),
                "damageType", finding.getDamageType().name(),
                "severity", finding.getSeverity().name());

        switch (request.action()) {
            case CONFIRM -> finding.setReviewStatus(FindingReviewStatus.CONFIRMED);
            case REJECT -> finding.setReviewStatus(FindingReviewStatus.REJECTED);
            case CORRECT -> {
                applyFindingCorrection(finding, request.correctedValue());
                finding.setReviewStatus(FindingReviewStatus.CORRECTED);
            }
        }
        findings.save(finding);
        feedback.save(buildFeedback(reportIdForClaim(finding.getClaimId()), findingId, null, request, original));
    }

    /** Records adjuster feedback on an extracted field and updates its review status/corrected value. */
    @Transactional
    public void reviewField(UUID fieldId, ReviewActionRequest request) {
        ExtractedField field = fields.findById(fieldId)
                .orElseThrow(() -> new NotFoundException("Field not found: " + fieldId));
        Map<String, Object> original = Map.of(
                "rawValue", field.getRawValue() == null ? "" : field.getRawValue(),
                "normalizedValue", field.getNormalizedValue() == null ? "" : field.getNormalizedValue());

        switch (request.action()) {
            case CONFIRM -> field.setReviewStatus(FieldReviewStatus.CONFIRMED);
            case REJECT -> {
                // FieldReviewStatus has no REJECTED state per the DDL; leave status as-is, feedback row records it.
            }
            case CORRECT -> {
                Object value = request.correctedValue() == null ? null : request.correctedValue().get("value");
                field.setCorrectedValue(value == null ? null : value.toString());
                field.setReviewStatus(FieldReviewStatus.CORRECTED);
            }
        }
        fields.save(field);
        feedback.save(buildFeedback(reportIdForClaim(claimIdForField(field)), null, fieldId, request, original));
    }

    private void applyFindingCorrection(DamageFinding finding, Map<String, Object> correction) {
        if (correction == null) {
            return;
        }
        if (correction.get("part") instanceof String part && !part.isBlank()) {
            finding.setPart(part);
        }
        if (correction.get("damageType") instanceof String damageType) {
            finding.setDamageType(DamageType.valueOf(damageType));
        }
        if (correction.get("severity") instanceof String severity) {
            finding.setSeverity(Severity.valueOf(severity));
        }
    }

    private UUID claimIdForField(ExtractedField field) {
        DocumentExtraction doc = documentExtractions.findById(field.getDocumentId())
                .orElseThrow(() -> new NotFoundException("Document not found: " + field.getDocumentId()));
        ClaimFile file = files.findById(doc.getFileId())
                .orElseThrow(() -> new NotFoundException("File not found: " + doc.getFileId()));
        return file.getClaimId();
    }

    private UUID reportIdForClaim(UUID claimId) {
        return reports.findTopByClaimIdOrderByVersionDesc(claimId).map(ClaimReport::getId)
                .orElseThrow(() -> new ConflictException("No report exists yet for claim " + claimId));
    }

    private AdjusterFeedback buildFeedback(UUID reportId, UUID findingId, UUID fieldId, ReviewActionRequest request,
                                           Map<String, Object> original) {
        AdjusterFeedback fb = new AdjusterFeedback();
        fb.setReportId(reportId);
        fb.setFindingId(findingId);
        fb.setFieldId(fieldId);
        fb.setAdjusterId(request.adjusterId());
        fb.setAction(request.action());
        fb.setOriginalValue(original);
        fb.setCorrectedValue(request.correctedValue());
        fb.setComment(request.comment());
        return fb;
    }
}
