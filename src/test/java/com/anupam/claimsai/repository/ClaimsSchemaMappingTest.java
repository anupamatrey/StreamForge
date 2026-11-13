package com.anupam.claimsai.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.config.ClaimsPersistenceConfig;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimReport;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.DocType;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.entity.OutboxEvent;
import com.anupam.claimsai.entity.OutboxStatus;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.ShotType;
import com.anupam.claimsai.entity.TriageCategory;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real V1__init.sql through Flyway and lets Hibernate validate every entity against it
 * (ddl-auto=validate), then round-trips the trickier column types.
 */
@DataJpaTest
@Testcontainers
@ContextConfiguration(classes = ClaimsPersistenceConfig.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ClaimsSchemaMappingTest {

    private static final String SHA = "a".repeat(64);

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private ClaimRepository claims;
    @Autowired
    private ClaimFileRepository files;
    @Autowired
    private ProcessingRunRepository runs;
    @Autowired
    private ImageAnalysisRepository images;
    @Autowired
    private ClaimReportRepository reports;
    @Autowired
    private OutboxEventRepository outbox;
    @Autowired
    private EntityManager em;

    @Test
    void claimDefaultsAndRoundTrip() {
        Claim saved = claims.saveAndFlush(newClaim("CLM-1"));
        em.clear();

        Claim loaded = claims.findById(saved.getId()).orElseThrow();
        assertEquals(ClaimStatus.OPEN, loaded.getStatus());
        assertEquals("CLM-1", loaded.getClaimNumber());
        assertTrue(claims.existsByClaimNumber("CLM-1"));
    }

    @Test
    void fileSha256IsUniquePerClaim() {
        Claim claim = claims.saveAndFlush(newClaim("CLM-2"));
        files.saveAndFlush(newFile(claim.getId()));

        ClaimFile duplicate = newFile(claim.getId());
        assertThrows(DataIntegrityViolationException.class, () -> files.saveAndFlush(duplicate));
    }

    @Test
    void fileEnumsAndFixedWidthHashRoundTrip() {
        Claim claim = claims.saveAndFlush(newClaim("CLM-3"));
        ClaimFile file = newFile(claim.getId());
        file.setDocType(DocType.POLICE_REPORT);
        file.setDocTypeConfidence(new BigDecimal("0.912"));
        UUID id = files.saveAndFlush(file).getId();
        em.clear();

        ClaimFile loaded = files.findById(id).orElseThrow();
        assertEquals(SHA, loaded.getSha256());
        assertEquals(FileStatus.UPLOADED, loaded.getStatus());
        assertEquals(DocType.POLICE_REPORT, loaded.getDocType());
        assertEquals(0, new BigDecimal("0.912").compareTo(loaded.getDocTypeConfidence()));
        assertTrue(files.findByClaimIdAndSha256(claim.getId(), SHA).isPresent());
    }

    @Test
    void jsonbColumnsRoundTrip() {
        Claim claim = claims.saveAndFlush(newClaim("CLM-4"));
        ClaimFile file = files.saveAndFlush(newFile(claim.getId()));

        ProcessingRun run = new ProcessingRun();
        run.setClaimId(claim.getId());
        run.setFileId(file.getId());
        run.setStage(ProcessingStage.IMAGE_ANALYSIS);
        run.setUsage(Map.of("promptTokens", 12, "latencyMs", 340));
        UUID runId = runs.saveAndFlush(run).getId();

        ImageAnalysis analysis = new ImageAnalysis();
        analysis.setFileId(file.getId());
        analysis.setRunId(runId);
        analysis.setShotType(ShotType.FRONT_LEFT);
        analysis.setQualityIssues(List.of("blurry", "too_dark"));
        analysis.setExif(Map.of("Make", "Canon"));
        analysis.setGpsLat(new BigDecimal("40.712776"));
        analysis.setUsable(false);
        analysis.setPerceptualHash("f0f0f0f0f0f0f0f0");
        images.saveAndFlush(analysis);
        em.clear();

        ProcessingRun loadedRun = runs.findById(runId).orElseThrow();
        assertEquals(340, ((Number) loadedRun.getUsage().get("latencyMs")).intValue());

        ImageAnalysis loaded = images.findById(file.getId()).orElseThrow();
        assertEquals(List.of("blurry", "too_dark"), loaded.getQualityIssues());
        assertEquals("Canon", loaded.getExif().get("Make"));
        assertEquals(ShotType.FRONT_LEFT, loaded.getShotType());
        assertEquals(false, loaded.getUsable());
        assertEquals(1, images.findByPerceptualHash("f0f0f0f0f0f0f0f0").size());
    }

    @Test
    void reportVersionsAndOutboxIdempotency() {
        Claim claim = claims.saveAndFlush(newClaim("CLM-5"));

        ClaimReport report = new ClaimReport();
        report.setClaimId(claim.getId());
        report.setVersion(1);
        report.setReportJson(Map.of("summary", Map.of("parts", List.of("hood"))));
        report.setTriageCategory(TriageCategory.FAST_TRACK);
        report.setEstimatedCostMin(new BigDecimal("1200.50"));
        reports.saveAndFlush(report);
        em.clear();

        ClaimReport latest = reports.findTopByClaimIdOrderByVersionDesc(claim.getId()).orElseThrow();
        assertEquals(1, latest.getVersion());
        assertNotNull(latest.getReportJson().get("summary"));

        OutboxEvent event = new OutboxEvent();
        event.setClaimId(claim.getId());
        event.setReportId(latest.getId());
        event.setEventType("CLAIM_REPORT_READY");
        event.setPayload(Map.of("claimId", claim.getId().toString()));
        event.setIdempotencyKey(claim.getId() + ":v1");
        outbox.saveAndFlush(event);
        assertEquals(OutboxStatus.PENDING, outbox.findByIdempotencyKey(claim.getId() + ":v1").orElseThrow().getStatus());

        // Last statement: a failed insert aborts the surrounding Postgres transaction.
        OutboxEvent same = new OutboxEvent();
        same.setClaimId(claim.getId());
        same.setEventType("CLAIM_REPORT_READY");
        same.setPayload(Map.of());
        same.setIdempotencyKey(claim.getId() + ":v1");
        assertThrows(DataIntegrityViolationException.class, () -> outbox.saveAndFlush(same));
    }

    private static Claim newClaim(String number) {
        Claim claim = new Claim();
        claim.setClaimNumber(number);
        claim.setPolicyNumber("POL-1");
        return claim;
    }

    private static ClaimFile newFile(UUID claimId) {
        ClaimFile file = new ClaimFile();
        file.setClaimId(claimId);
        file.setFileKind(FileKind.IMAGE);
        file.setOriginalFilename("front.jpg");
        file.setMimeType("image/jpeg");
        file.setSizeBytes(1024);
        file.setSha256(SHA);
        file.setStorageKey("claims/" + claimId + "/front.jpg");
        return file;
    }
}
