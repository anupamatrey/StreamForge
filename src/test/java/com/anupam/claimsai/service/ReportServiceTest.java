package com.anupam.claimsai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.pipeline.ClaimStatusService;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReportServiceTest {

    private final ClaimReportRepository reports = mock(ClaimReportRepository.class);
    private final ReviewTaskRepository reviewTasks = mock(ReviewTaskRepository.class);
    private final OutboxEventRepository outboxEvents = mock(OutboxEventRepository.class);
    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final ClaimFileRepository files = mock(ClaimFileRepository.class);
    private ReportService service;

    @BeforeEach
    void setUp() {
        when(reports.save(any(ClaimReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEvents.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(claims.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reviewTasks.save(any(ReviewTask.class))).thenAnswer(inv -> inv.getArgument(0));
        ClaimStatusService claimStatus = new ClaimStatusService(claims);
        ClaimService claimService = new ClaimService(claims);
        service = new ReportService(reports, reviewTasks, outboxEvents, claimStatus, claimService, claims, files);
        when(files.findByClaimId(any())).thenReturn(List.of());
    }

    @Test
    void approvingPendingReviewReportCreatesOutboxEventAndAdvancesClaim() {
        UUID claimId = UUID.randomUUID();
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        report.setClaimId(claimId);
        report.setVersion(1);
        report.setStatus(ReportStatus.PENDING_REVIEW);
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(reports.findClaimIdById(report.getId())).thenReturn(Optional.of(claimId));
        when(outboxEvents.findByIdempotencyKey(claimId + ":v1")).thenReturn(Optional.empty());
        ReviewTask task = new ReviewTask();
        task.setId(UUID.randomUUID());
        task.setClaimId(claimId);
        task.setTaskType(ReviewTaskType.REPORT_APPROVAL);
        task.setStatus(ReviewTaskStatus.OPEN);
        when(reviewTasks.findByClaimIdAndTaskTypeAndStatusNot(claimId, ReviewTaskType.REPORT_APPROVAL,
                ReviewTaskStatus.DONE)).thenReturn(List.of(task));
        Claim claim = new Claim();
        claim.setId(claimId);
        claim.setClaimNumber("CLM-1");
        claim.setPolicyNumber("POL-1");
        claim.setStatus(ClaimStatus.PENDING_REVIEW);
        when(claims.findById(claimId)).thenReturn(Optional.of(claim));
        when(claims.findByIdForUpdate(claimId)).thenReturn(Optional.of(claim));

        service.approve(report.getId());

        assertEquals(ReportStatus.APPROVED, report.getStatus());
        assertEquals(ReviewTaskStatus.DONE, task.getStatus());
        assertEquals(ClaimStatus.REPORT_READY, claim.getStatus());
        verify(outboxEvents).save(any(OutboxEvent.class));
    }

    @Test
    void approvingAlreadyApprovedReportIsNoOp() {
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        report.setClaimId(UUID.randomUUID());
        report.setVersion(1);
        report.setStatus(ReportStatus.APPROVED);
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(reports.findClaimIdById(report.getId())).thenReturn(Optional.of(report.getClaimId()));
        when(claims.findByIdForUpdate(report.getClaimId())).thenReturn(Optional.of(new Claim()));

        service.approve(report.getId());

        verify(outboxEvents, never()).save(any());
        verify(reports, never()).save(any());
    }

    @Test
    void approvingDraftReportThrowsConflict() {
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        report.setClaimId(UUID.randomUUID());
        report.setVersion(1);
        report.setStatus(ReportStatus.DRAFT);
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(reports.findClaimIdById(report.getId())).thenReturn(Optional.of(report.getClaimId()));
        when(claims.findByIdForUpdate(report.getClaimId())).thenReturn(Optional.of(new Claim()));

        assertThrows(ConflictException.class, () -> service.approve(report.getId()));
    }

    @Test
    void approvingReportWhileClaimProcessingIsRejected() {
        UUID reportId = UUID.randomUUID();
        UUID claimId = UUID.randomUUID();
        Claim claim = new Claim();
        claim.setStatus(ClaimStatus.PROCESSING);
        ClaimReport report = new ClaimReport();
        report.setStatus(ReportStatus.PENDING_REVIEW);
        when(reports.findClaimIdById(reportId)).thenReturn(Optional.of(claimId));
        when(claims.findByIdForUpdate(claimId)).thenReturn(Optional.of(claim));
        when(reports.findById(reportId)).thenReturn(Optional.of(report));

        assertThrows(ConflictException.class, () -> service.approve(reportId));
        verify(outboxEvents, never()).save(any());
    }

    @Test
    void duplicateApprovalDoesNotCreateSecondOutboxEvent() {
        UUID claimId = UUID.randomUUID();
        ClaimReport report = new ClaimReport();
        report.setId(UUID.randomUUID());
        report.setClaimId(claimId);
        report.setVersion(2);
        report.setStatus(ReportStatus.PENDING_REVIEW);
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(reports.findClaimIdById(report.getId())).thenReturn(Optional.of(claimId));
        when(outboxEvents.findByIdempotencyKey(claimId + ":v2")).thenReturn(Optional.of(new OutboxEvent()));
        when(reviewTasks.findByClaimIdAndTaskTypeAndStatusNot(any(), any(), any())).thenReturn(List.of());
        Claim claim = new Claim();
        claim.setId(claimId);
        claim.setStatus(ClaimStatus.PENDING_REVIEW);
        when(claims.findById(claimId)).thenReturn(Optional.of(claim));
        when(claims.findByIdForUpdate(claimId)).thenReturn(Optional.of(claim));

        service.approve(report.getId());

        verify(outboxEvents, never()).save(any());
    }
}
