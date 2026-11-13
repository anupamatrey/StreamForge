package com.anupam.claimsai.pipeline;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.ai.ConsistencyChecker;
import com.anupam.claimsai.ai.ConsistencyFacts;
import com.anupam.claimsai.ai.ConsistencyFinding;
import com.anupam.claimsai.ai.CostEstimate;
import com.anupam.claimsai.ai.CostEstimator;
import com.anupam.claimsai.ai.LocalComponent;
import com.anupam.claimsai.ai.ReportFacts;
import com.anupam.claimsai.ai.ReportNarrativeGenerator;
import com.anupam.claimsai.config.ClaimsReportProperties;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.ClaimVehicle;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.FraudSignal;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.entity.Severity;
import com.anupam.claimsai.entity.TriageCategory;
import com.anupam.claimsai.entity.VehicleRole;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.ClaimReportRepository;
import com.anupam.claimsai.repository.ClaimVehicleRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Claim-level finalization: fraud rules, consistency check, cost estimate, narrative, a new versioned
 * claim_report (superseding the previous one) and a REPORT_APPROVAL review task.
 */
@Service
public class ReportGenerationService {

    private static final Logger log = LoggerFactory.getLogger(ReportGenerationService.class);
    private static final LocalComponent COST_ESTIMATE = new LocalComponent("cost-estimate-v1");

    private final ClaimRepository claims;
    private final ClaimReportRepository reports;
    private final ClaimVehicleRepository vehicles;
    private final DamageFindingRepository damageFindings;
    private final ExtractedFieldRepository extractedFields;
    private final FraudRuleEngine fraudRules;
    private final ConsistencyChecker consistencyChecker;
    private final ReportNarrativeGenerator narrativeGenerator;
    private final CostEstimator costEstimator;
    private final AiCallRecorder recorder;
    private final ClaimStatusService claimStatus;
    private final ReviewTaskService reviewTasks;
    private final ClaimsReportProperties props;
    private final ClaimFileRepository files;

    public ReportGenerationService(ClaimRepository claims, ClaimReportRepository reports,
                                   ClaimVehicleRepository vehicles, DamageFindingRepository damageFindings,
                                   ExtractedFieldRepository extractedFields, FraudRuleEngine fraudRules,
                                   ConsistencyChecker consistencyChecker, ReportNarrativeGenerator narrativeGenerator,
                                   CostEstimator costEstimator, AiCallRecorder recorder, ClaimStatusService claimStatus,
                                   ReviewTaskService reviewTasks, ClaimsReportProperties props,
                                   ClaimFileRepository files) {
        this.claims = claims;
        this.reports = reports;
        this.vehicles = vehicles;
        this.damageFindings = damageFindings;
        this.extractedFields = extractedFields;
        this.fraudRules = fraudRules;
        this.consistencyChecker = consistencyChecker;
        this.narrativeGenerator = narrativeGenerator;
        this.costEstimator = costEstimator;
        this.recorder = recorder;
        this.claimStatus = claimStatus;
        this.reviewTasks = reviewTasks;
        this.props = props;
        this.files = files;
    }

    /**
     * Runs claim-level finalization. A pessimistic lock on the claim row serializes concurrent calls (two files
     * finishing near-simultaneously); a unique (claim_id, version) constraint is the secondary safety net.
     */
    @Transactional
    public ClaimReport finalizeClaim(UUID claimId) {
        Claim claim = claims.findByIdForUpdate(claimId).orElseThrow(() -> new NotFoundException("Claim not found: " + claimId));
        if (claim.getStatus() != ClaimStatus.PROCESSING || files.countByClaimIdAndStatusIn(claimId,
                java.util.Set.of(FileStatus.UPLOADED, FileStatus.QUEUED, FileStatus.PROCESSING)) > 0) {
            throw new ConflictException("Claim is not ready for finalization");
        }

        List<FraudSignal> fraud = fraudRules.evaluate(claim);
        ClaimVehicle insured = vehicles.findByClaimId(claimId).stream()
                .filter(v -> v.getRole() == VehicleRole.INSURED).findFirst().orElse(null);
        List<DamageFinding> findings = damageFindings.findByClaimId(claimId);
        List<ExtractedField> fields = extractedFields.findByClaimId(claimId);

        List<ConsistencyFinding> consistencyIssues = recorder.record(claimId, null, ProcessingStage.FRAUD_CHECK,
                consistencyChecker, () -> consistencyChecker.check(buildConsistencyFacts(claim, insured, findings, fields)))
                .value();

        CostTotal cost = estimateCost(claimId, findings);
        boolean totalLossLikely = findings.stream().anyMatch(f -> f.getSeverity() == Severity.TOTAL);
        TriageCategory triage = triage(fraud, consistencyIssues, findings, cost);

        String narrative = recorder.record(claimId, null, ProcessingStage.REPORT_GENERATION, narrativeGenerator,
                () -> narrativeGenerator.generate(buildReportFacts(claim, insured, findings, fraud, consistencyIssues,
                        cost, totalLossLikely))).value();

        ClaimReport report = buildReport(claim, insured, findings, fraud, consistencyIssues, cost, totalLossLikely,
                triage, narrative);
        try {
            supersedePrevious(claimId);
            report = reports.saveAndFlush(report);
        } catch (DataIntegrityViolationException e) {
            // Another thread already inserted this version concurrently; treat as a no-op.
            log.info("Claim {} report version {} already exists; skipping duplicate finalization", claimId,
                    report.getVersion());
            return reports.findTopByClaimIdOrderByVersionDesc(claimId).orElseThrow();
        }

        if (!reviewTasks.hasOpenTask(claimId, ReviewTaskType.REPORT_APPROVAL)) {
            reviewTasks.create(claimId, null, ReviewTaskType.REPORT_APPROVAL,
                    "Claim report v" + report.getVersion() + " is ready for adjuster approval");
        }
        claimStatus.transition(claimId, ClaimStatus.PENDING_REVIEW);
        return report;
    }

    private void supersedePrevious(UUID claimId) {
        for (ClaimReport prior : reports.findByClaimIdAndStatusNot(claimId, ReportStatus.SUPERSEDED)) {
            if (prior.getStatus() == ReportStatus.DRAFT || prior.getStatus() == ReportStatus.PENDING_REVIEW) {
                prior.setStatus(ReportStatus.SUPERSEDED);
                reports.save(prior);
            }
        }
    }

    private CostTotal estimateCost(UUID claimId, List<DamageFinding> findings) {
        return recorder.record(claimId, null, ProcessingStage.REPORT_GENERATION, COST_ESTIMATE, () -> {
            BigDecimal min = BigDecimal.ZERO;
            BigDecimal max = BigDecimal.ZERO;
            for (DamageFinding f : findings) {
                CostEstimate estimate = costEstimator.estimate(f.getPart(), f.getDamageType(), f.getSeverity());
                min = min.add(estimate.low());
                max = max.add(estimate.high());
            }
            return new CostTotal(min, max);
        }).value();
    }

    private static ConsistencyFacts buildConsistencyFacts(Claim claim, ClaimVehicle insured,
                                                          List<DamageFinding> findings, List<ExtractedField> fields) {
        return new ConsistencyFacts(claim.getLossDescription(), vehicleSummary(insured), damageSummaries(findings),
                fieldSummaries(fields));
    }

    private static ReportFacts buildReportFacts(Claim claim, ClaimVehicle insured, List<DamageFinding> findings,
                                                List<FraudSignal> fraud, List<ConsistencyFinding> consistency,
                                                CostTotal cost, boolean totalLossLikely) {
        return new ReportFacts(claim.getClaimNumber(), claim.getLossDescription(), vehicleSummary(insured),
                damageSummaries(findings), fraudSummaries(fraud),
                consistency.stream().map(c -> c.category() + ": " + c.description()).toList(),
                cost.min() + "-" + cost.max() + " USD", totalLossLikely);
    }

    private ClaimReport buildReport(Claim claim, ClaimVehicle insured, List<DamageFinding> findings,
                                    List<FraudSignal> fraud, List<ConsistencyFinding> consistency, CostTotal cost,
                                    boolean totalLossLikely, TriageCategory triage, String narrative) {
        int nextVersion = reports.findTopByClaimIdOrderByVersionDesc(claim.getId()).map(r -> r.getVersion() + 1)
                .orElse(1);
        ClaimReport report = new ClaimReport();
        report.setClaimId(claim.getId());
        report.setVersion(nextVersion);
        report.setStatus(ReportStatus.PENDING_REVIEW);
        report.setNarrative(narrative);
        report.setTriageCategory(triage);
        report.setEstimatedCostMin(cost.min());
        report.setEstimatedCostMax(cost.max());
        report.setTotalLossLikely(totalLossLikely);
        report.setOverallConfidence(overallConfidence(findings));

        Map<String, Object> json = new LinkedHashMap<>();
        json.put("vehicle", vehicleSummary(insured));
        json.put("damageFindings", damageSummaries(findings));
        json.put("fraudSignals", fraudSummaries(fraud));
        json.put("consistencyIssues", consistency.stream().map(c -> Map.of("category", c.category(), "description",
                c.description(), "confidence", c.confidence())).toList());
        json.put("estimatedCostMin", cost.min());
        json.put("estimatedCostMax", cost.max());
        json.put("totalLossLikely", totalLossLikely);
        json.put("triageCategory", triage.name());
        json.put("generatedAt", Instant.now().toString());
        report.setReportJson(json);
        return report;
    }

    private BigDecimal overallConfidence(List<DamageFinding> findings) {
        if (findings.isEmpty()) {
            return null;
        }
        BigDecimal sum = findings.stream().map(DamageFinding::getConfidence).filter(c -> c != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long count = findings.stream().filter(f -> f.getConfidence() != null).count();
        return count == 0 ? null : sum.divide(BigDecimal.valueOf(count), 3, java.math.RoundingMode.HALF_UP);
    }

    private TriageCategory triage(List<FraudSignal> fraud, List<ConsistencyFinding> consistency,
                                  List<DamageFinding> findings, CostTotal cost) {
        boolean highFraud = fraud.stream().anyMatch(f -> f.getScore().doubleValue() >= props.fraudReviewScoreThreshold());
        if (highFraud) {
            return TriageCategory.SIU_REVIEW;
        }
        boolean lowConfidenceFindings = findings.stream().anyMatch(f -> f.getConfidence() != null
                && f.getConfidence().doubleValue() < props.lowConfidenceThreshold());
        if (!consistency.isEmpty() || lowConfidenceFindings || !fraud.isEmpty()) {
            return TriageCategory.COMPLEX;
        }
        if (findings.isEmpty() && cost.max().compareTo(BigDecimal.valueOf(2000)) <= 0) {
            return TriageCategory.FAST_TRACK;
        }
        return TriageCategory.STANDARD;
    }

    private static String vehicleSummary(ClaimVehicle v) {
        if (v == null) {
            return "No vehicle information on file";
        }
        StringBuilder sb = new StringBuilder();
        if (v.getModelYear() != null) {
            sb.append(v.getModelYear()).append(' ');
        }
        if (v.getMake() != null) {
            sb.append(v.getMake()).append(' ');
        }
        if (v.getModel() != null) {
            sb.append(v.getModel()).append(' ');
        }
        if (v.getVin() != null) {
            sb.append("(VIN ").append(v.getVin()).append(')');
        }
        return sb.toString().strip();
    }

    private static List<String> damageSummaries(List<DamageFinding> findings) {
        List<String> out = new ArrayList<>();
        for (DamageFinding f : findings) {
            out.add(f.getPart() + ": " + f.getDamageType() + " (" + f.getSeverity() + ")"
                    + (f.isPreExistingSuspected() ? " [pre-existing suspected]" : ""));
        }
        return out;
    }

    private static List<String> fraudSummaries(List<FraudSignal> fraud) {
        return fraud.stream().map(f -> f.getSignalType() + " (score " + f.getScore() + ")").toList();
    }

    private static List<String> fieldSummaries(List<ExtractedField> fields) {
        List<String> out = new ArrayList<>();
        for (ExtractedField field : fields) {
            String value = field.getNormalizedValue() != null ? field.getNormalizedValue() : field.getRawValue();
            if (value != null) {
                out.add(field.getFieldName() + ": " + value);
            }
        }
        return out;
    }

    private record CostTotal(BigDecimal min, BigDecimal max) {
    }
}
