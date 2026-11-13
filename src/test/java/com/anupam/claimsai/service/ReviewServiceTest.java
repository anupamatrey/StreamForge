package com.anupam.claimsai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.dto.ReviewActionRequest;
import com.anupam.claimsai.entity.AdjusterFeedback;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FeedbackAction;
import com.anupam.claimsai.entity.FieldReviewStatus;
import com.anupam.claimsai.entity.FindingReviewStatus;
import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.repository.AdjusterFeedbackRepository;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReviewServiceTest {

    private final ReviewTaskRepository reviewTasks = mock(ReviewTaskRepository.class);
    private final DamageFindingRepository findings = mock(DamageFindingRepository.class);
    private final ExtractedFieldRepository fields = mock(ExtractedFieldRepository.class);
    private final DocumentExtractionRepository documentExtractions = mock(DocumentExtractionRepository.class);
    private final ClaimFileRepository claimFiles = mock(ClaimFileRepository.class);
    private final ClaimReportRepository reports = mock(ClaimReportRepository.class);
    private final AdjusterFeedbackRepository feedback = mock(AdjusterFeedbackRepository.class);
    private ReviewService service;

    @BeforeEach
    void setUp() {
        when(findings.save(any(DamageFinding.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fields.save(any(ExtractedField.class))).thenAnswer(inv -> inv.getArgument(0));
        when(feedback.save(any(AdjusterFeedback.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reviewTasks.save(any(ReviewTask.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new ReviewService(reviewTasks, findings, fields, documentExtractions, claimFiles, reports,
                feedback);
    }

    @Test
    void confirmingAFindingSetsConfirmedStatus() {
        DamageFinding finding = new DamageFinding();
        finding.setId(UUID.randomUUID());
        finding.setClaimId(UUID.randomUUID());
        finding.setPart("hood");
        finding.setDamageType(DamageType.DENT);
        finding.setSeverity(Severity.MINOR);
        when(findings.findById(finding.getId())).thenReturn(Optional.of(finding));
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        when(reports.findTopByClaimIdOrderByVersionDesc(finding.getClaimId())).thenReturn(Optional.of(report));

        service.reviewFinding(finding.getId(), new ReviewActionRequest(FeedbackAction.CONFIRM, "adj-1", null, null));

        assertEquals(FindingReviewStatus.CONFIRMED, finding.getReviewStatus());
        verify(feedback).save(any(AdjusterFeedback.class));
    }

    @Test
    void correctingAFindingAppliesOverridesAndMarksCorrected() {
        DamageFinding finding = new DamageFinding();
        finding.setId(UUID.randomUUID());
        finding.setClaimId(UUID.randomUUID());
        finding.setPart("hood");
        finding.setDamageType(DamageType.DENT);
        finding.setSeverity(Severity.MINOR);
        when(findings.findById(finding.getId())).thenReturn(Optional.of(finding));
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        when(reports.findTopByClaimIdOrderByVersionDesc(finding.getClaimId())).thenReturn(Optional.of(report));

        ReviewActionRequest request = new ReviewActionRequest(FeedbackAction.CORRECT, "adj-1",
                Map.of("part", "rear_bumper", "severity", "SEVERE"), "adjuster correction");
        service.reviewFinding(finding.getId(), request);

        assertEquals("rear_bumper", finding.getPart());
        assertEquals(Severity.SEVERE, finding.getSeverity());
        assertEquals(FindingReviewStatus.CORRECTED, finding.getReviewStatus());
    }

    @Test
    void correctingAFieldSetsCorrectedValueAndStatus() {
        ExtractedField field = new ExtractedField();
        field.setId(UUID.randomUUID());
        field.setDocumentId(UUID.randomUUID());
        field.setFieldName("vin");
        when(fields.findById(field.getId())).thenReturn(Optional.of(field));
        DocumentExtraction doc = new DocumentExtraction();
        doc.setId(field.getDocumentId());
        doc.setFileId(UUID.randomUUID());
        when(documentExtractions.findById(field.getDocumentId())).thenReturn(Optional.of(doc));
        ClaimFile file = new ClaimFile();
        file.setId(doc.getFileId());
        UUID claimId = UUID.randomUUID();
        file.setClaimId(claimId);
        when(claimFiles.findById(doc.getFileId())).thenReturn(Optional.of(file));
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        when(reports.findTopByClaimIdOrderByVersionDesc(claimId)).thenReturn(Optional.of(report));

        ReviewActionRequest request = new ReviewActionRequest(FeedbackAction.CORRECT, "adj-2",
                Map.of("value", "1HGCM82633A004352"), null);
        service.reviewField(field.getId(), request);

        assertEquals("1HGCM82633A004352", field.getCorrectedValue());
        assertEquals(FieldReviewStatus.CORRECTED, field.getReviewStatus());
    }

    @Test
    void reviewingFindingWithoutAnyReportThrowsConflict() {
        DamageFinding finding = new DamageFinding();
        finding.setId(UUID.randomUUID());
        finding.setClaimId(UUID.randomUUID());
        finding.setPart("hood");
        finding.setDamageType(DamageType.DENT);
        finding.setSeverity(Severity.MINOR);
        when(findings.findById(finding.getId())).thenReturn(Optional.of(finding));
        when(reports.findTopByClaimIdOrderByVersionDesc(finding.getClaimId())).thenReturn(Optional.empty());

        assertThrows(ConflictException.class, () -> service.reviewFinding(finding.getId(),
                new ReviewActionRequest(FeedbackAction.CONFIRM, "adj-1", null, null)));
    }

    @Test
    void completingTaskMarksDoneAndSetsAssignee() {
        ReviewTask task = new ReviewTask();
        task.setId(UUID.randomUUID());
        task.setStatus(ReviewTaskStatus.OPEN);
        when(reviewTasks.findById(task.getId())).thenReturn(Optional.of(task));

        service.completeTask(task.getId(), "adjuster-x");

        assertEquals(ReviewTaskStatus.DONE, task.getStatus());
        assertEquals("adjuster-x", task.getAssignedTo());
    }
}
