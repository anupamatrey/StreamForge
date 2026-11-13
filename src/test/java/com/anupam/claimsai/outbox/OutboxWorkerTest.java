package com.anupam.claimsai.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.config.OutboxProperties;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.pipeline.ClaimStatusService;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OutboxWorkerTest {

    private final OutboxEventRepository events = mock(OutboxEventRepository.class);
    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final ClaimReportRepository reports = mock(ClaimReportRepository.class);
    private final ClaimSystemClient client = mock(ClaimSystemClient.class);
    private ClaimStatusService claimStatus;
    private OutboxWorker worker;

    @BeforeEach
    void setUp() {
        when(events.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        when(claims.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reports.save(any(ClaimReport.class))).thenAnswer(inv -> inv.getArgument(0));
        claimStatus = new ClaimStatusService(claims);
        OutboxProperties props = new OutboxProperties(0, 0, 3, 100, null);
        @SuppressWarnings("unchecked")
        ObjectProvider<com.anupam.claimsai.mock.MockOutboxEventConsumer> mockEvents = mock(ObjectProvider.class);
        worker = new OutboxWorker(events, claims, reports, claimStatus, client, props, mockEvents);
    }

    private static OutboxEvent pendingEvent() {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setClaimId(UUID.randomUUID());
        event.setReportId(UUID.randomUUID());
        event.setEventType("CLAIM_REPORT_APPROVED");
        event.setStatus(OutboxStatus.PENDING);
        event.setPayload(Map.of());
        return event;
    }

    @Test
    void successfulSendUpdatesClaimReportAndEvent() {
        OutboxEvent event = pendingEvent();
        when(events.findById(event.getId())).thenReturn(Optional.of(event));
        Claim claim = new Claim();
        claim.setId(event.getClaimId());
        claim.setStatus(ClaimStatus.REPORT_READY);
        when(claims.findById(event.getClaimId())).thenReturn(Optional.of(claim));
        ClaimReport report = new ClaimReport();
        report.setId(event.getReportId());
        report.setStatus(ReportStatus.APPROVED);
        when(reports.findById(event.getReportId())).thenReturn(Optional.of(report));
        when(client.send(eq(event.getClaimId()), anyString(), any())).thenReturn("EXT-123");

        worker.send(event.getId());

        assertEquals(OutboxStatus.SENT, event.getStatus());
        assertEquals("EXT-123", claim.getExternalClaimId());
        assertEquals(ClaimStatus.SENT_TO_CLAIM_SYSTEM, claim.getStatus());
        assertEquals(ReportStatus.SENT, report.getStatus());
    }

    @Test
    void failedSendSchedulesRetryWithBackoff() {
        OutboxEvent event = pendingEvent();
        when(events.findById(event.getId())).thenReturn(Optional.of(event));
        when(client.send(any(), anyString(), any())).thenThrow(new ClaimSystemException("boom"));
        Instant before = Instant.now();

        worker.send(event.getId());

        assertEquals(1, event.getAttempts());
        assertEquals(OutboxStatus.PENDING, event.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(event.getLastError().contains("boom"));
        org.junit.jupiter.api.Assertions.assertTrue(event.getNextAttemptAt().isAfter(before));
        verify(claims, never()).save(any());
    }

    @Test
    void permanentlyFailsAfterMaxAttempts() {
        OutboxEvent event = pendingEvent();
        event.setAttempts(2);
        when(events.findById(event.getId())).thenReturn(Optional.of(event));
        when(client.send(any(), anyString(), any())).thenThrow(new ClaimSystemException("down"));

        worker.send(event.getId());

        assertEquals(OutboxStatus.FAILED, event.getStatus());
        assertEquals(3, event.getAttempts());
    }

    @Test
    void nonPendingEventIsSkipped() {
        OutboxEvent event = pendingEvent();
        event.setStatus(OutboxStatus.SENT);
        when(events.findById(event.getId())).thenReturn(Optional.of(event));

        worker.send(event.getId());

        verify(client, never()).send(any(), anyString(), any());
    }
}
