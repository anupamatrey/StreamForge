package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.anupam.claimsai.config.ClaimsPersistenceConfig;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.ReviewTask;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import com.anupam.claimsai.repository.ReviewTaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest
@Testcontainers
@ContextConfiguration(classes = ClaimsPersistenceConfig.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(RetryReservationService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RetryConcurrencyIntegrationTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired ClaimRepository claims;
    @Autowired ClaimFileRepository files;
    @Autowired RetryReservationService reservation;
    @Autowired DocumentExtractionRepository extractions;
    @Autowired ExtractedFieldRepository fields;
    @Autowired ProcessingRunRepository runs;
    @Autowired ReviewTaskRepository tasks;

    @Test
    void simultaneousReservationsOnlyAllowOneRetry() throws Exception {
        Claim claim = new Claim();
        claim.setClaimNumber("CLM-RETRY-" + UUID.randomUUID());
        claim.setPolicyNumber("TEST");
        claim.setStatus(ClaimStatus.PENDING_REVIEW);
        claim = claims.saveAndFlush(claim);
        ClaimFile file = new ClaimFile();
        file.setClaimId(claim.getId());
        file.setFileKind(FileKind.IMAGE);
        file.setOriginalFilename("test.png");
        file.setMimeType("image/png");
        file.setSizeBytes(1);
        file.setSha256("a".repeat(64));
        file.setStorageKey("test");
        file.setStatus(FileStatus.NEEDS_REVIEW);
        file.setRejectionReason("AI analysis failed: AiException");
        UUID fileId = files.saveAndFlush(file).getId();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> reserve(start, fileId));
            var second = executor.submit(() -> reserve(start, fileId));
            start.countDown();
            assertEquals(1, first.get(20, TimeUnit.SECONDS) + second.get(20, TimeUnit.SECONDS));
        }

        ClaimFile saved = files.findById(fileId).orElseThrow();
        assertEquals(FileStatus.QUEUED, saved.getStatus());
        assertEquals(null, saved.getRejectionReason());
        assertEquals(ClaimStatus.PROCESSING, claims.findById(claim.getId()).orElseThrow().getStatus());
    }

    @Test
    void reservationRemovesStaleExtractionButKeepsRunAndTechnicalReviewHistory() {
            Claim claim = new Claim();
            claim.setClaimNumber("CLM-RETRY-" + UUID.randomUUID());
            claim.setPolicyNumber("TEST");
            claim.setStatus(ClaimStatus.PENDING_REVIEW);
            claim = claims.saveAndFlush(claim);
            ClaimFile file = new ClaimFile();
            file.setClaimId(claim.getId());
            file.setFileKind(FileKind.DOCUMENT);
            file.setOriginalFilename("test.pdf");
            file.setMimeType("application/pdf");
            file.setSizeBytes(1);
            file.setSha256("b".repeat(64));
            file.setStorageKey("test");
            file.setStatus(FileStatus.NEEDS_REVIEW);
            file.setRejectionReason("Field extraction failed");
            file = files.saveAndFlush(file);
            ProcessingRun run = new ProcessingRun();
            run.setClaimId(claim.getId());
            run.setFileId(file.getId());
            run.setStage(ProcessingStage.FIELD_EXTRACT);
            run = runs.saveAndFlush(run);
            DocumentExtraction extraction = new DocumentExtraction();
            extraction.setFileId(file.getId());
            extraction.setRunId(run.getId());
            extraction = extractions.saveAndFlush(extraction);
            ExtractedField field = new ExtractedField();
            field.setDocumentId(extraction.getId());
            field.setFieldName("report_number");
            field = fields.saveAndFlush(field);
            ReviewTask task = new ReviewTask();
            task.setClaimId(claim.getId());
            task.setFileId(file.getId());
            task.setTaskType(ReviewTaskType.LOW_CONFIDENCE);
            task.setReason("Field extraction failed");
            task = tasks.saveAndFlush(task);

            reservation.reserve(file.getId());

            assertEquals(false, extractions.findById(extraction.getId()).isPresent());
            assertEquals(false, fields.findById(field.getId()).isPresent());
            assertEquals(true, runs.findById(run.getId()).isPresent());
            assertEquals(ReviewTaskStatus.OPEN, tasks.findById(task.getId()).orElseThrow().getStatus());
    }

    private int reserve(CountDownLatch start, UUID fileId) throws InterruptedException {
        start.await();
        try {
            reservation.reserve(fileId);
            return 1;
        } catch (ConflictException e) {
            return 0;
        }
    }
}
