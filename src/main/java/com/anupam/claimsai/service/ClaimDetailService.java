package com.anupam.claimsai.service;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.dto.DamageFindingResponse;
import com.anupam.claimsai.dto.DocumentExtractionResponse;
import com.anupam.claimsai.dto.ExtractedFieldResponse;
import com.anupam.claimsai.dto.FraudSignalResponse;
import com.anupam.claimsai.dto.ProcessingRunResponse;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.FraudSignalRepository;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only queries for claim sub-resources (findings, documents, fraud signals, timeline). */
@Service
@Transactional(readOnly = true)
public class ClaimDetailService {

    private final ClaimService claimService;
    private final DamageFindingRepository findings;
    private final DocumentExtractionRepository documents;
    private final ExtractedFieldRepository extractedFields;
    private final FraudSignalRepository fraudSignals;
    private final ProcessingRunRepository processingRuns;

    public ClaimDetailService(ClaimService claimService, DamageFindingRepository findings,
                              DocumentExtractionRepository documents, ExtractedFieldRepository extractedFields,
                              FraudSignalRepository fraudSignals, ProcessingRunRepository processingRuns) {
        this.claimService = claimService;
        this.findings = findings;
        this.documents = documents;
        this.extractedFields = extractedFields;
        this.fraudSignals = fraudSignals;
        this.processingRuns = processingRuns;
    }

    public Page<DamageFindingResponse> findings(UUID claimId, Pageable pageable) {
        claimService.getEntity(claimId);
        return findings.findByClaimId(claimId, pageable).map(DamageFindingResponse::from);
    }

    public Page<DocumentExtractionResponse> documents(UUID claimId, Pageable pageable) {
        claimService.getEntity(claimId);
        return documents.findByClaimId(claimId, pageable)
                .map(d -> DocumentExtractionResponse.from(d,
                        extractedFields.findByDocumentId(d.getId()).stream()
                                .map(ExtractedFieldResponse::from).toList()));
    }

    public Page<FraudSignalResponse> fraudSignals(UUID claimId, Pageable pageable) {
        claimService.getEntity(claimId);
        return fraudSignals.findByClaimId(claimId, pageable).map(FraudSignalResponse::from);
    }

    public List<ProcessingRunResponse> timeline(UUID claimId) {
        claimService.getEntity(claimId);
        return processingRuns.findByClaimIdOrderByStartedAtAsc(claimId).stream()
                .map(ProcessingRunResponse::from).toList();
    }
}
