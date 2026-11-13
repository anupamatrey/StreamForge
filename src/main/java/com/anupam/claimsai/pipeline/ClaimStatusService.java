package com.anupam.claimsai.pipeline;

import java.util.UUID;

import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.ClaimRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimStatusService {

    private final ClaimRepository claims;

    public ClaimStatusService(ClaimRepository claims) {
        this.claims = claims;
    }

    /** Moves the claim to {@code to}; a no-op when it is already there. */
    @Transactional
    public Claim transition(UUID claimId, ClaimStatus to) {
        Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
        if (claim.getStatus() == to) {
            return claim;
        }
        ClaimStatusTransitions.assertAllowed(claim.getStatus(), to);
        claim.setStatus(to);
        return claims.save(claim);
    }
}
