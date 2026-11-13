package com.anupam.claimsai.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.config.OutboxProperties;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.mock.MockOutboxEventConsumer;
import com.anupam.claimsai.pipeline.ClaimStatusService;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls pending outbox_event rows and pushes them through {@link ClaimSystemClient}, with exponential backoff
 * and a bounded number of attempts. Each event is idempotent via its unique idempotency_key.
 */
@Component
public class OutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);
    private static final int ERROR_MAX_LENGTH = 500;

    private final OutboxEventRepository events;
    private final ClaimRepository claims;
    private final ClaimReportRepository reports;
    private final ClaimStatusService claimStatus;
    private final ClaimSystemClient client;
    private final OutboxProperties props;
    private final ObjectProvider<MockOutboxEventConsumer> mockEvents;

    public OutboxWorker(OutboxEventRepository events, ClaimRepository claims, ClaimReportRepository reports,
                        ClaimStatusService claimStatus, ClaimSystemClient client, OutboxProperties props,
                        ObjectProvider<MockOutboxEventConsumer> mockEvents) {
        this.events = events;
        this.claims = claims;
        this.reports = reports;
        this.claimStatus = claimStatus;
        this.client = client;
        this.props = props;
        this.mockEvents = mockEvents;
    }

    @Scheduled(fixedDelayString = "${claims.outbox.poll-interval-ms:5000}")
    public void pollAndSend() {
        List<OutboxEvent> batch = events.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                OutboxStatus.PENDING, Instant.now(), PageRequest.of(0, props.batchSize()));
        for (OutboxEvent event : batch) {
            send(event.getId());
        }
    }

    @Transactional
    public void send(UUID eventId) {
        OutboxEvent event = events.findById(eventId).orElse(null);
        if (event == null || event.getStatus() != OutboxStatus.PENDING) {
            return;
        }
        try {
            String externalId = dispatch(event);
            event.setStatus(OutboxStatus.SENT);
            event.setSentAt(Instant.now());
            event.setLastError(null);
            events.save(event);
            onSendSucceeded(event, externalId);
        } catch (RuntimeException e) {
            onSendFailed(event, e);
        }
    }

    private String dispatch(OutboxEvent event) {
        if ("CLAIM_REPORT_APPROVED".equals(event.getEventType())) {
            return client.send(event.getClaimId(), event.getEventType(), event.getPayload());
        }
        MockOutboxEventConsumer consumer = mockEvents.getIfAvailable();
        if (consumer == null) {
            throw new ClaimSystemException("No demo event consumer configured for " + event.getEventType());
        }
        consumer.handle(event.getEventType(), event.getPayload());
        return null;
    }

    private void onSendSucceeded(OutboxEvent event, String externalId) {
        if (!"CLAIM_REPORT_APPROVED".equals(event.getEventType())) {
            log.info("Outbox event {} handled internally ({})", event.getId(), event.getEventType());
            return;
        }
        Claim claim = claims.findById(event.getClaimId()).orElse(null);
        if (claim != null) {
            claim.setExternalClaimId(externalId);
            claims.save(claim);
            claimStatus.transition(claim.getId(), ClaimStatus.SENT_TO_CLAIM_SYSTEM);
        }
        if (event.getReportId() != null) {
            reports.findById(event.getReportId()).ifPresent(report -> {
                report.setStatus(ReportStatus.SENT);
                reports.save(report);
            });
        }
        log.info("Outbox event {} sent for claim {} (external id {})", event.getId(), event.getClaimId(), externalId);
    }

    private void onSendFailed(OutboxEvent event, RuntimeException e) {
        int attempts = event.getAttempts() + 1;
        event.setAttempts(attempts);
        event.setLastError(describe(e));
        if (attempts >= props.maxAttempts()) {
            event.setStatus(OutboxStatus.FAILED);
            log.error("Outbox event {} for claim {} failed permanently after {} attempts", event.getId(),
                    event.getClaimId(), attempts, e);
        } else {
            long delay = props.backoffMillis() * (1L << (attempts - 1));
            event.setNextAttemptAt(Instant.now().plusMillis(delay));
            log.warn("Outbox event {} for claim {} failed (attempt {}); retrying at {}", event.getId(),
                    event.getClaimId(), attempts, event.getNextAttemptAt());
        }
        events.save(event);
    }

    private static String describe(Throwable e) {
        String text = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        return text.length() > ERROR_MAX_LENGTH ? text.substring(0, ERROR_MAX_LENGTH) : text;
    }
}
