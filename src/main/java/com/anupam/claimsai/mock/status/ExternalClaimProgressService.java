package com.anupam.claimsai.mock.status;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterClaim;
import com.anupam.claimsai.mock.claimscenter.MockClaimsCenterRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.OutboxEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExternalClaimProgressService {

    private final ClaimRepository claims;
    private final ClaimReportRepository reports;
    private final OutboxEventRepository outbox;
    private final MockClaimsCenterRepository externalClaims;

    public ExternalClaimProgressService(ClaimRepository claims, ClaimReportRepository reports,
                                        OutboxEventRepository outbox, MockClaimsCenterRepository externalClaims) {
        this.claims = claims;
        this.reports = reports;
        this.outbox = outbox;
        this.externalClaims = externalClaims;
    }

    @Transactional(readOnly = true)
    public ExternalClaimProgressResponse get(UUID claimId) {
        Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
        MockClaimsCenterClaim external = externalClaims.findTopByWorkbenchClaimIdOrderByReportVersionDesc(claimId)
                .orElse(null);
        Optional<OutboxEvent> delivery = reports.findByClaimIdOrderByVersionDesc(claimId, PageRequest.of(0, 10))
                .stream()
                .filter(r -> r.getStatus() == ReportStatus.APPROVED || r.getStatus() == ReportStatus.SENT)
                .flatMap(r -> outbox.findByIdempotencyKey(claimId + ":v" + r.getVersion()).stream())
                .max(Comparator.comparing(OutboxEvent::getCreatedAt));
        String outboxError = delivery.map(OutboxEvent::getLastError).orElse(null);
        String latestError = external != null && external.getLatestError() != null ? external.getLatestError() : outboxError;
        return new ExternalClaimProgressResponse("SIMULATED_EXTERNAL_CLAIM_FLOW", claimId, claim.getStatus(),
                external != null ? external.getExternalClaimReference() : claim.getExternalClaimId(),
                delivery.map(OutboxEvent::getStatus).orElse(null),
                external != null ? external.getStatus() : null,
                external != null ? external.getPaymentReference() : null,
                external != null ? external.getPaymentStatus() : null,
                latestError);
    }
}
