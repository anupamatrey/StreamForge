package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.*;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.*;
import com.anupam.claimsai.service.ClaimService;
import org.junit.jupiter.api.Test;

class PipelineRetryTest {
    private final ClaimFileRepository files = mock(ClaimFileRepository.class);
    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final ClaimReportRepository reports = mock(ClaimReportRepository.class);
    private final ReviewTaskRepository tasks = mock(ReviewTaskRepository.class);
    private final FileStatusService status = mock(FileStatusService.class);
    private final QueueService queue = mock(QueueService.class);
    private final RetryReservationService reservation = new RetryReservationService(files, claims, reports, tasks,
            mock(DamageFindingRepository.class), mock(DocumentExtractionRepository.class),
            mock(ExtractedFieldRepository.class), mock(ImageAnalysisRepository.class));
    private final PipelineService pipeline = new PipelineService(files, mock(ClaimService.class), status,
            mock(ClaimStatusService.class), queue, reservation);

    private ClaimFile file(FileStatus state, String reason) {
        ClaimFile file = new ClaimFile();
        file.setId(UUID.randomUUID());
        file.setClaimId(UUID.randomUUID());
        file.setStatus(state);
        file.setRejectionReason(reason);
        return file;
    }

    private Claim setup(ClaimFile file, ClaimStatus state) {
        Claim claim = new Claim();
        claim.setId(file.getClaimId());
        claim.setStatus(state);
        when(files.findClaimIdById(file.getId())).thenReturn(Optional.of(file.getClaimId()));
        when(files.findByIdForUpdate(file.getId())).thenReturn(Optional.of(file));
        when(claims.findByIdForUpdate(file.getClaimId())).thenReturn(Optional.of(claim));
        return claim;
    }

    @Test void technicalFailuresAreEligibleAndValidationReviewsAreNot() {
        assertTrue(PipelineService.isRetryable(file(FileStatus.FAILED, null)));
        for (String reason : List.of("AI analysis failed: AiException", "Document classification failed",
                "Field extraction failed")) {
            assertTrue(PipelineService.isRetryable(file(FileStatus.NEEDS_REVIEW, reason)));
        }
        for (String reason : List.of("Document needs adjuster review", "Invalid VIN check digit",
                "Low confidence fields: vin", "No readable text found in the document")) {
            assertFalse(PipelineService.isRetryable(file(FileStatus.NEEDS_REVIEW, reason)));
        }
        for (FileStatus state : List.of(FileStatus.UPLOADED, FileStatus.QUEUED, FileStatus.PROCESSING,
                FileStatus.PROCESSED, FileStatus.REJECTED)) {
            assertFalse(PipelineService.isRetryable(file(state, "AI analysis failed: AiException")));
        }
    }

    @Test void retryQueuesOnlyRequestedFileAndRejectsDuplicate() {
        ClaimFile file = file(FileStatus.NEEDS_REVIEW, "Field extraction failed");
        Claim claim = setup(file, ClaimStatus.PENDING_REVIEW);
        assertEquals(file.getClaimId(), pipeline.retryFile(file.getId()));
        assertEquals(FileStatus.QUEUED, file.getStatus());
        assertNull(file.getRejectionReason());
        assertEquals(ClaimStatus.PROCESSING, claim.getStatus());
        assertThrows(ConflictException.class, () -> pipeline.retryFile(file.getId()));
        verify(queue, times(1)).enqueue(file.getId());
        verify(files, never()).findByClaimId(any());
    }

    @Test void completedClaimsAndHumanReviewsAreRejected() {
        for (ClaimStatus state : List.of(ClaimStatus.SENT_TO_CLAIM_SYSTEM, ClaimStatus.CLOSED)) {
            ClaimFile file = file(FileStatus.FAILED, null);
            setup(file, state);
            assertThrows(ConflictException.class, () -> pipeline.retryFile(file.getId()));
        }
        ClaimFile file = file(FileStatus.NEEDS_REVIEW, "Document needs adjuster review");
        setup(file, ClaimStatus.PENDING_REVIEW);
        assertThrows(ConflictException.class, () -> pipeline.retryFile(file.getId()));
        verifyNoInteractions(queue);
    }

    @Test void missingFileReturnsNotFound() {
        assertThrows(NotFoundException.class, () -> pipeline.retryFile(UUID.randomUUID()));
        verifyNoInteractions(queue);
    }

    @Test void queueFailureIsNotReportedAsSuccess() {
        ClaimFile file = file(FileStatus.FAILED, "error");
        setup(file, ClaimStatus.PENDING_REVIEW);
        doThrow(new QueueFullException("full", null)).when(queue).enqueue(file.getId());
        assertThrows(QueueFullException.class, () -> pipeline.retryFile(file.getId()));
        verify(status).transition(eq(file.getId()), eq(FileStatus.FAILED), contains("queue"));
    }

    @Test void staleReportIsSupersededAndApprovalTaskClosed() {
        ClaimFile file = file(FileStatus.FAILED, "error");
        setup(file, ClaimStatus.PENDING_REVIEW);
        ClaimReport report = new ClaimReport();
        report.setStatus(ReportStatus.PENDING_REVIEW);
        ReviewTask task = new ReviewTask();
        when(reports.findByClaimIdAndStatusNot(file.getClaimId(), ReportStatus.SUPERSEDED))
                .thenReturn(List.of(report));
        when(tasks.findByClaimIdAndTaskTypeAndStatusNot(file.getClaimId(), ReviewTaskType.REPORT_APPROVAL,
                ReviewTaskStatus.DONE)).thenReturn(List.of(task));
        pipeline.retryFile(file.getId());
        assertEquals(ReportStatus.SUPERSEDED, report.getStatus());
        assertEquals(ReviewTaskStatus.DONE, task.getStatus());
    }

    @Test void approvedReportCannotBeRetriedWhileOutboxMaySendIt() {
        ClaimFile file = file(FileStatus.FAILED, "error");
        setup(file, ClaimStatus.REPORT_READY);
        ClaimReport report = new ClaimReport();
        report.setStatus(ReportStatus.APPROVED);
        when(reports.findByClaimIdAndStatusNot(file.getClaimId(), ReportStatus.SUPERSEDED))
                .thenReturn(List.of(report));
        assertThrows(ConflictException.class, () -> pipeline.retryFile(file.getId()));
        verifyNoInteractions(queue);
    }
}
