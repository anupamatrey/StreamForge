package com.anupam.claimsai.service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import com.anupam.claimsai.dto.ClaimResponse;
import com.anupam.claimsai.dto.CreateClaimRequest;
import com.anupam.claimsai.dto.UpdateClaimRequest;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.ClaimRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String SUFFIX_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final ClaimRepository claims;
    private final SecureRandom random = new SecureRandom();

    public ClaimService(ClaimRepository claims) {
        this.claims = claims;
    }

    @Transactional
    public ClaimResponse create(CreateClaimRequest request) {
        Claim claim = new Claim();
        claim.setClaimNumber(nextClaimNumber());
        claim.setPolicyNumber(request.policyNumber().trim());
        claim.setLossDate(request.lossDate());
        claim.setLossLocation(request.lossLocation());
        claim.setLossDescription(request.lossDescription());
        claim.setReportedBy(request.reportedBy());
        return ClaimResponse.from(claims.save(claim));
    }

    @Transactional(readOnly = true)
    public Page<ClaimResponse> list(ClaimStatus status, Pageable pageable) {
        Page<Claim> page = status == null ? claims.findAll(pageable) : claims.findByStatus(status, pageable);
        return page.map(ClaimResponse::from);
    }

    @Transactional(readOnly = true)
    public ClaimResponse get(UUID id) {
        return ClaimResponse.from(getEntity(id));
    }

    @Transactional
    public ClaimResponse update(UUID id, UpdateClaimRequest request) {
        Claim claim = getEntity(id);
        if (request.lossDate() != null) {
            claim.setLossDate(request.lossDate());
        }
        if (request.lossLocation() != null) {
            claim.setLossLocation(request.lossLocation());
        }
        if (request.lossDescription() != null) {
            claim.setLossDescription(request.lossDescription());
        }
        if (request.reportedBy() != null) {
            claim.setReportedBy(request.reportedBy());
        }
        return ClaimResponse.from(claims.save(claim));
    }

    public Claim getEntity(UUID id) {
        return claims.findById(id).orElseThrow(() -> new NotFoundException("Claim not found: " + id));
    }

    private String nextClaimNumber() {
        String prefix = "CLM-" + LocalDate.now(ZoneOffset.UTC).format(DATE) + "-";
        String number;
        do {
            StringBuilder suffix = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                suffix.append(SUFFIX_CHARS.charAt(random.nextInt(SUFFIX_CHARS.length())));
            }
            number = prefix + suffix;
        } while (claims.existsByClaimNumber(number));
        return number;
    }
}
