package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anupam.claimsai.ai.stub.StubDocumentClassifier;
import com.anupam.claimsai.ai.stub.StubFieldExtractor;
import com.anupam.claimsai.config.DocumentProperties;
import com.anupam.claimsai.document.DocumentTextExtractor;
import com.anupam.claimsai.document.FieldValidators;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DocType;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FieldValidationStatus;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import com.anupam.claimsai.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Runs the real stage code with the stub AI implementations; only persistence is mocked. */
class DocumentStageTest {

    private final FileStorageService storage = mock(FileStorageService.class);
    private final ProcessingRunRepository runs = mock(ProcessingRunRepository.class);
    private final DocumentResultWriter writer = mock(DocumentResultWriter.class);
    private final ReviewTaskService reviewTasks = mock(ReviewTaskService.class);
    private DocumentStage stage;

    @BeforeEach
    void setUp() {
        when(runs.save(any(ProcessingRun.class))).thenAnswer(inv -> {
            ProcessingRun run = inv.getArgument(0);
            if (run.getId() == null) {
                run.setId(UUID.randomUUID());
            }
            return run;
        });
        DocumentProperties props = new DocumentProperties(null, null, 0, 0, 0, 0);
        stage = new DocumentStage(storage, new DocumentTextExtractor(pdf -> Optional.empty(), props),
                new StubDocumentClassifier(), new StubFieldExtractor(), new FieldValidators(),
                new AiCallRecorder(runs), writer, reviewTasks, props);
    }

    private ClaimFile textFile(String content) {
        ClaimFile file = new ClaimFile();
        file.setId(UUID.randomUUID());
        file.setClaimId(UUID.randomUUID());
        file.setFileKind(FileKind.DOCUMENT);
        file.setMimeType("text/plain");
        file.setStorageKey("k");
        when(storage.open("k")).thenReturn(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
        return file;
    }

    @SuppressWarnings("unchecked")
    private List<ExtractedField> savedFields(DocType type) {
        ArgumentCaptor<List<ExtractedField>> captor = ArgumentCaptor.forClass(List.class);
        verify(writer).write(any(), any(DocumentExtraction.class), eq(type), any(), captor.capture());
        return captor.getValue();
    }

    private static final String GOOD_REPORT = """
            POLICE REPORT
            Report Number: PR-2026-1234
            Date of Incident: 03/15/2026
            Location: 5th Ave and Main St
            Reporting Officer: J. Smith
            """;

    @Test
    void completePoliceReportIsProcessed() throws Exception {
        StageResult result = stage.process(textFile(GOOD_REPORT));

        assertEquals(FileStatus.PROCESSED, result.status());
        List<ExtractedField> fields = savedFields(DocType.POLICE_REPORT);
        assertEquals("2026-03-15", fields.stream().filter(f -> f.getFieldName().equals("incident_date"))
                .findFirst().orElseThrow().getNormalizedValue());
        verify(reviewTasks, never()).create(any(), any(), any(), any());
    }

    @Test
    void missingRequiredFieldNeedsReview() throws Exception {
        StageResult result = stage.process(textFile("POLICE REPORT\nReport Number: PR-1\n"));

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        assertTrue(savedFields(DocType.POLICE_REPORT).stream()
                .anyMatch(f -> f.getFieldName().equals("incident_date")
                        && f.getValidationStatus() == FieldValidationStatus.MISSING));
        verify(reviewTasks).create(any(), any(), eq(ReviewTaskType.VALIDATION_FAILED), any());
    }

    @Test
    void invalidDateNeedsReview() throws Exception {
        StageResult result = stage.process(textFile(GOOD_REPORT.replace("03/15/2026", "someday")));

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        verify(reviewTasks).create(any(), any(), eq(ReviewTaskType.VALIDATION_FAILED), any());
    }

    @Test
    void lowConfidenceFieldCreatesReviewTask() throws Exception {
        StageResult result = stage.process(textFile(GOOD_REPORT.replace("PR-2026-1234", "PR-2026-12?4")));

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        verify(reviewTasks).create(any(), any(), eq(ReviewTaskType.LOW_CONFIDENCE), any());
    }

    @Test
    void unknownDocumentTypeNeedsReviewWithoutFields() throws Exception {
        StageResult result = stage.process(textFile("Grocery list: milk, eggs and bread for the week"));

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        assertTrue(savedFields(DocType.UNKNOWN).isEmpty());
        verify(reviewTasks).create(any(), any(), eq(ReviewTaskType.LOW_CONFIDENCE), any());
    }

    @Test
    void emptyDocumentNeedsReview() throws Exception {
        StageResult result = stage.process(textFile("   "));

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        verify(writer).write(any(), any(DocumentExtraction.class), eq(DocType.UNKNOWN), any(), anyList());
        verify(reviewTasks).create(any(), any(), eq(ReviewTaskType.VALIDATION_FAILED), any());
    }

    @Test
    void repairEstimateAmountIsNormalized() throws Exception {
        StageResult result = stage.process(textFile("""
                Repair Estimate
                Estimate Number: E-77
                Estimate Date: 2026-03-20
                Total Amount: $2,450.00
                """));

        assertEquals(FileStatus.PROCESSED, result.status());
        assertEquals("2450.00", savedFields(DocType.REPAIR_ESTIMATE).stream()
                .filter(f -> f.getFieldName().equals("total_amount")).findFirst().orElseThrow().getNormalizedValue());
    }
}
