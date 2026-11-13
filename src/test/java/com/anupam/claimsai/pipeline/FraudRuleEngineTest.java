package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.config.ClaimsReportProperties;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimVehicle;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FraudSignal;
import com.anupam.claimsai.entity.FraudSignalType;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.VehicleRole;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimVehicleRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.FraudSignalRepository;
import com.anupam.claimsai.repository.ImageAnalysisRepository;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FraudRuleEngineTest {

    private final ClaimFileRepository claimFiles = mock(ClaimFileRepository.class);
    private final ImageAnalysisRepository imageAnalyses = mock(ImageAnalysisRepository.class);
    private final DamageFindingRepository damageFindings = mock(DamageFindingRepository.class);
    private final DocumentExtractionRepository documentExtractions = mock(DocumentExtractionRepository.class);
    private final ExtractedFieldRepository extractedFields = mock(ExtractedFieldRepository.class);
    private final ClaimVehicleRepository vehicles = mock(ClaimVehicleRepository.class);
    private final FraudSignalRepository signals = mock(FraudSignalRepository.class);
    private final ProcessingRunRepository runs = mock(ProcessingRunRepository.class);
    private FraudRuleEngine engine;

    @BeforeEach
    void setUp() {
        when(runs.save(any(ProcessingRun.class))).thenAnswer(inv -> {
            ProcessingRun run = inv.getArgument(0);
            if (run.getId() == null) {
                run.setId(UUID.randomUUID());
            }
            return run;
        });
        when(signals.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(damageFindings.findByClaimId(any())).thenReturn(List.of());
        when(vehicles.findByClaimId(any())).thenReturn(List.of());
        when(extractedFields.findByClaimId(any())).thenReturn(List.of());

        ClaimsReportProperties props = new ClaimsReportProperties(0, 0, 0, 0, 0, 0);
        engine = new FraudRuleEngine(claimFiles, imageAnalyses, damageFindings, documentExtractions, extractedFields,
                vehicles, signals, new AiCallRecorder(runs), props);
    }

    private static ClaimFile imageFile(UUID claimId) {
        ClaimFile f = new ClaimFile();
        f.setId(UUID.randomUUID());
        f.setClaimId(claimId);
        f.setFileKind(FileKind.IMAGE);
        return f;
    }

    private static ImageAnalysis analysis(UUID fileId, String hash) {
        ImageAnalysis a = new ImageAnalysis();
        a.setFileId(fileId);
        a.setPerceptualHash(hash);
        return a;
    }

    @Test
    void identicalPerceptualHashesFlagDuplicateImage() {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        ClaimFile f1 = imageFile(claim.getId());
        ClaimFile f2 = imageFile(claim.getId());
        when(claimFiles.findByClaimId(claim.getId())).thenReturn(List.of(f1, f2));
        when(imageAnalyses.findByFileIdIn(any())).thenReturn(
                List.of(analysis(f1.getId(), "0000000000000000"), analysis(f2.getId(), "0000000000000000")));

        List<FraudSignal> found = engine.evaluate(claim);

        assertEquals(1, found.size());
        assertEquals(FraudSignalType.DUPLICATE_IMAGE, found.get(0).getSignalType());
    }

    @Test
    void preExistingSuspectedFindingCreatesSignal() {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        when(claimFiles.findByClaimId(claim.getId())).thenReturn(List.of());
        DamageFinding finding = new DamageFinding();
        finding.setId(UUID.randomUUID());
        finding.setFileId(UUID.randomUUID());
        finding.setPart("front_bumper");
        finding.setPreExistingSuspected(true);
        when(damageFindings.findByClaimId(claim.getId())).thenReturn(List.of(finding));

        List<FraudSignal> found = engine.evaluate(claim);

        assertEquals(1, found.size());
        assertEquals(FraudSignalType.PRE_EXISTING_DAMAGE, found.get(0).getSignalType());
    }

    @Test
    void mismatchedVinOnDocumentFlagsVinMismatch() {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        when(claimFiles.findByClaimId(claim.getId())).thenReturn(List.of());
        ClaimVehicle insured = new ClaimVehicle();
        insured.setRole(VehicleRole.INSURED);
        insured.setVin("1HGCM82633A004352");
        when(vehicles.findByClaimId(claim.getId())).thenReturn(List.of(insured));

        com.anupam.claimsai.entity.ExtractedField field = new com.anupam.claimsai.entity.ExtractedField();
        field.setId(UUID.randomUUID());
        field.setDocumentId(UUID.randomUUID());
        field.setFieldName(com.anupam.claimsai.document.DocumentFields.VIN);
        field.setNormalizedValue("DIFFERENTVIN12345");
        when(extractedFields.findByClaimId(claim.getId())).thenReturn(List.of(field));
        when(documentExtractions.findById(field.getDocumentId())).thenReturn(java.util.Optional.empty());

        List<FraudSignal> found = engine.evaluate(claim);

        assertEquals(1, found.size());
        assertEquals(FraudSignalType.VIN_MISMATCH, found.get(0).getSignalType());
    }

    @Test
    void noSignalsWhenNothingSuspicious() {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        when(claimFiles.findByClaimId(claim.getId())).thenReturn(List.of());

        List<FraudSignal> found = engine.evaluate(claim);

        assertTrue(found.isEmpty());
    }
}
