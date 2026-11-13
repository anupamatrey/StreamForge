package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.ai.LookupTableCostEstimator;
import com.anupam.claimsai.ai.stub.StubConsistencyChecker;
import com.anupam.claimsai.ai.stub.StubReportNarrativeGenerator;
import com.anupam.claimsai.config.ClaimsReportProperties;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.DamageType;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FraudSignal;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.entity.TriageCategory;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimVehicleRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.FraudSignalRepository;
import com.anupam.claimsai.repository.ImageAnalysisRepository;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Runs the real finalization orchestration with stub AI implementations; only persistence is mocked. */
class ReportGenerationServiceTest {

    private final ClaimRepository claims = mock(ClaimRepository.class);
    private final ClaimReportRepository reports = mock(ClaimReportRepository.class);
    private final ClaimVehicleRepository vehicles = mock(ClaimVehicleRepository.class);
    private final DamageFindingRepository damageFindings = mock(DamageFindingRepository.class);
    private final ExtractedFieldRepository extractedFields = mock(ExtractedFieldRepository.class);
    private final ClaimFileRepository claimFiles = mock(ClaimFileRepository.class);
    private final ImageAnalysisRepository imageAnalyses = mock(ImageAnalysisRepository.class);
    private final DocumentExtractionRepository documentExtractions = mock(DocumentExtractionRepository.class);
    private final FraudSignalRepository fraudSignals = mock(FraudSignalRepository.class);
    private final ProcessingRunRepository runs = mock(ProcessingRunRepository.class);
    private final ReviewTaskService reviewTasks = mock(ReviewTaskService.class);
    private ReportGenerationService service;

    @BeforeEach
    void setUp() {
        when(runs.save(any(ProcessingRun.class))).thenAnswer(inv -> {
            ProcessingRun run = inv.getArgument(0);
            if (run.getId() == null) {
                run.setId(UUID.randomUUID());
            }
            return run;
        });
        when(reports.save(any(ClaimReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reports.saveAndFlush(any(ClaimReport.class))).thenAnswer(inv -> {
            ClaimReport r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(UUID.randomUUID());
            }
            return r;
        });
        when(reports.findByClaimIdAndStatusNot(any(), any())).thenReturn(List.of());
        when(reports.findTopByClaimIdOrderByVersionDesc(any())).thenReturn(Optional.empty());
        when(vehicles.findByClaimId(any())).thenReturn(List.of());
        when(extractedFields.findByClaimId(any())).thenReturn(List.of());
        when(claimFiles.findByClaimId(any())).thenReturn(List.of());
        when(fraudSignals.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        AiCallRecorder recorder = new AiCallRecorder(runs);
        ClaimsReportProperties props = new ClaimsReportProperties(0, 0, 0, 0, 0, 0);
        FraudRuleEngine fraudRules = new FraudRuleEngine(claimFiles, imageAnalyses, damageFindings,
                documentExtractions, extractedFields, vehicles, fraudSignals, recorder, props);
        ClaimStatusService claimStatus = new ClaimStatusService(claims);

        service = new ReportGenerationService(claims, reports, vehicles, damageFindings, extractedFields, fraudRules,
                new StubConsistencyChecker(), new StubReportNarrativeGenerator(), new LookupTableCostEstimator(),
                recorder, claimStatus, reviewTasks, props, claimFiles);
    }

    private static Claim claimInProcessing() {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        claim.setClaimNumber("CLM-1");
        claim.setPolicyNumber("POL-1");
        claim.setLossDescription("Minor fender bender in a parking lot");
        claim.setStatus(ClaimStatus.PROCESSING);
        return claim;
    }

    @Test
    void finalizesClaimAndCreatesVersionOneReport() {
        Claim claim = claimInProcessing();
        when(claims.findByIdForUpdate(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        DamageFinding finding = new DamageFinding();
        finding.setId(UUID.randomUUID());
        finding.setFileId(UUID.randomUUID());
        finding.setPart("front_bumper");
        finding.setDamageType(DamageType.DENT);
        finding.setSeverity(Severity.MODERATE);
        finding.setConfidence(new BigDecimal("0.9"));
        when(damageFindings.findByClaimId(claim.getId())).thenReturn(List.of(finding));
        when(reviewTasks.hasOpenTask(any(), any())).thenReturn(false);

        ClaimReport report = service.finalizeClaim(claim.getId());

        assertEquals(1, report.getVersion());
        assertEquals(ReportStatus.PENDING_REVIEW, report.getStatus());
        assertNotNull(report.getNarrative());
        assertFalse(report.getNarrative().isBlank());
        assertEquals(ClaimStatus.PENDING_REVIEW, claim.getStatus());
        verify(reviewTasks).create(eq(claim.getId()), isNull(), eq(ReviewTaskType.REPORT_APPROVAL), any());
    }

    @Test
    void noFindingsAndLowCostIsFastTracked() {
        Claim claim = claimInProcessing();
        claim.setLossDescription("Routine inspection, nothing found");
        when(claims.findByIdForUpdate(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        when(damageFindings.findByClaimId(claim.getId())).thenReturn(List.of());
        when(reviewTasks.hasOpenTask(any(), any())).thenReturn(false);

        ClaimReport report = service.finalizeClaim(claim.getId());

        assertEquals(TriageCategory.FAST_TRACK, report.getTriageCategory());
    }

    @Test
    void existingOpenReportApprovalTaskIsNotDuplicated() {
        Claim claim = claimInProcessing();
        when(claims.findByIdForUpdate(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(claims.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        when(damageFindings.findByClaimId(claim.getId())).thenReturn(List.of());
        when(reviewTasks.hasOpenTask(any(), any())).thenReturn(true);

        service.finalizeClaim(claim.getId());

        verify(reviewTasks, Mockito.never()).create(any(), any(), any(), any());
    }
}
