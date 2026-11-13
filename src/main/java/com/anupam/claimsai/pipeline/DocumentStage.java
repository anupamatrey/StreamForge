package com.anupam.claimsai.pipeline;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.anupam.claimsai.ai.DocumentClassification;
import com.anupam.claimsai.ai.DocumentClassifier;
import com.anupam.claimsai.ai.FieldExtractor;
import com.anupam.claimsai.ai.FieldResult;
import com.anupam.claimsai.ai.LocalComponent;
import com.anupam.claimsai.config.DocumentProperties;
import com.anupam.claimsai.document.DocumentFields;
import com.anupam.claimsai.document.DocumentTextExtractor;
import com.anupam.claimsai.document.ExtractedText;
import com.anupam.claimsai.document.FieldValidators;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DocType;
import com.anupam.claimsai.entity.DocumentValidationStatus;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FieldValidationStatus;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.pipeline.AiCallRecorder.Recorded;
import com.anupam.claimsai.service.ReviewTaskService;
import com.anupam.claimsai.storage.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Document pipeline: text extraction (OCR only without a text layer), AI classification, AI field extraction,
 * then code-based validation. Anything uncertain becomes a review task; nothing here throws for bad content.
 */
@Component
public class DocumentStage {

    private static final Logger log = LoggerFactory.getLogger(DocumentStage.class);

    private static final LocalComponent TEXT = new LocalComponent("document-text-v1");
    private static final LocalComponent VALIDATION = new LocalComponent("field-validation-v1");

    private final FileStorageService storage;
    private final DocumentTextExtractor textExtractor;
    private final DocumentClassifier classifier;
    private final FieldExtractor fieldExtractor;
    private final FieldValidators validators;
    private final AiCallRecorder recorder;
    private final DocumentResultWriter writer;
    private final ReviewTaskService reviewTasks;
    private final DocumentProperties props;

    public DocumentStage(FileStorageService storage, DocumentTextExtractor textExtractor,
                         DocumentClassifier classifier, FieldExtractor fieldExtractor, FieldValidators validators,
                         AiCallRecorder recorder, DocumentResultWriter writer, ReviewTaskService reviewTasks,
                         DocumentProperties props) {
        this.storage = storage;
        this.textExtractor = textExtractor;
        this.classifier = classifier;
        this.fieldExtractor = fieldExtractor;
        this.validators = validators;
        this.recorder = recorder;
        this.writer = writer;
        this.reviewTasks = reviewTasks;
        this.props = props;
    }

    public StageResult process(ClaimFile file) throws IOException {
        UUID claimId = file.getClaimId();
        byte[] bytes;
        try (InputStream in = storage.open(file.getStorageKey())) {
            bytes = in.readAllBytes();
        }

        Recorded<ExtractedText> extracted;
        try {
            extracted = recorder.record(claimId, file.getId(), ProcessingStage.TEXT_EXTRACT, TEXT, () -> {
                try {
                    return textExtractor.extract(bytes, file.getMimeType());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            return StageResult.rejected("The document could not be read. Please upload a valid, uncorrupted file.");
        }
        ExtractedText text = extracted.value();
        UUID runId = extracted.runId();

        if (text.isBlank()) {
            writer.write(file, DocumentResultWriter.newExtraction(runId, text.pageCount(), text.ocrUsed(), null,
                    DocumentValidationStatus.FAILED), DocType.UNKNOWN, null, List.of());
            reviewTasks.create(claimId, file.getId(), ReviewTaskType.VALIDATION_FAILED,
                    "No readable text found (scanned document and OCR unavailable or empty)");
            return StageResult.needsReview("No readable text found in the document");
        }

        DocumentClassification classification;
        try {
            classification = recorder.record(claimId, file.getId(), ProcessingStage.DOC_CLASSIFY, classifier,
                    () -> classifier.classify(text.text())).value();
        } catch (RuntimeException e) {
            log.warn("Classification failed for file {}: {}", file.getId(), e.getClass().getSimpleName());
            return finishUnclassified(file, text, runId, DocType.UNKNOWN, null, "Document classification failed");
        }
        DocType type = classification.docType();
        if (!DocumentFields.extractable().contains(type)) {
            return finishUnclassified(file, text, runId, type, classification.confidence(),
                    "Document type could not be determined");
        }

        List<FieldResult> results;
        try {
            results = recorder.record(claimId, file.getId(), ProcessingStage.FIELD_EXTRACT, fieldExtractor,
                    () -> fieldExtractor.extract(text.text(), type)).value();
        } catch (RuntimeException e) {
            log.warn("Field extraction failed for file {}: {}", file.getId(), e.getClass().getSimpleName());
            return finishUnclassified(file, text, runId, type, classification.confidence(),
                    "Field extraction failed");
        }

        List<ExtractedField> fields = recorder.record(claimId, file.getId(), ProcessingStage.VALIDATION, VALIDATION,
                () -> buildFields(type, results)).value();

        List<String> invalid = namesWith(fields, FieldValidationStatus.INVALID);
        List<String> missing = namesWith(fields, FieldValidationStatus.MISSING);
        List<String> lowConfidence = fields.stream()
                .filter(f -> f.getConfidence() != null && f.getConfidence().doubleValue() < props.lowConfidenceThreshold())
                .map(ExtractedField::getFieldName).toList();
        boolean typeUncertain = classification.confidence() < props.lowConfidenceThreshold();

        boolean clean = invalid.isEmpty() && missing.isEmpty() && lowConfidence.isEmpty() && !typeUncertain;
        writer.write(file, DocumentResultWriter.newExtraction(runId, text.pageCount(), text.ocrUsed(), text.text(),
                clean ? DocumentValidationStatus.PASSED
                        : (invalid.isEmpty() && missing.isEmpty() ? DocumentValidationStatus.NEEDS_REVIEW
                        : DocumentValidationStatus.FAILED)),
                type, classification.confidence(), fields);

        if (clean) {
            return StageResult.processed();
        }
        if (typeUncertain) {
            reviewTasks.create(claimId, file.getId(), ReviewTaskType.LOW_CONFIDENCE,
                    "Low confidence document type: " + type);
        }
        if (!lowConfidence.isEmpty()) {
            reviewTasks.create(claimId, file.getId(), ReviewTaskType.LOW_CONFIDENCE,
                    "Low confidence fields: " + String.join(", ", lowConfidence));
        }
        if (!invalid.isEmpty() || !missing.isEmpty()) {
            reviewTasks.create(claimId, file.getId(), ReviewTaskType.VALIDATION_FAILED, describe(invalid, missing));
        }
        return StageResult.needsReview("Document needs adjuster review");
    }

    private StageResult finishUnclassified(ClaimFile file, ExtractedText text, UUID runId, DocType type,
                                           Double confidence, String reason) {
        writer.write(file, DocumentResultWriter.newExtraction(runId, text.pageCount(), text.ocrUsed(), text.text(),
                DocumentValidationStatus.NEEDS_REVIEW), type, confidence, List.of());
        reviewTasks.create(file.getClaimId(), file.getId(), ReviewTaskType.LOW_CONFIDENCE, reason);
        return StageResult.needsReview(reason);
    }

    private List<ExtractedField> buildFields(DocType type, List<FieldResult> results) {
        Map<String, FieldResult> byName = results.stream()
                .collect(Collectors.toMap(FieldResult::name, r -> r, (a, b) -> a));
        List<String> required = DocumentFields.required(type);
        List<ExtractedField> fields = new ArrayList<>();
        for (String name : DocumentFields.expected(type)) {
            FieldResult result = byName.get(name);
            boolean isRequired = required.contains(name);
            if (result == null && !isRequired) {
                continue;
            }
            ExtractedField field = new ExtractedField();
            field.setFieldName(name);
            if (result == null) {
                field.setValidationStatus(FieldValidationStatus.MISSING);
            } else {
                FieldValidators.Validated v = validators.validate(name, result.rawValue());
                field.setRawValue(result.rawValue());
                field.setNormalizedValue(v.normalizedValue());
                field.setValidationStatus(v.status());
                field.setConfidence(BigDecimal.valueOf(Math.max(0, Math.min(1, result.confidence())))
                        .setScale(3, RoundingMode.HALF_UP));
                field.setPageNumber(result.pageNumber());
            }
            fields.add(field);
        }
        return fields;
    }

    private static List<String> namesWith(List<ExtractedField> fields, FieldValidationStatus status) {
        return fields.stream().filter(f -> f.getValidationStatus() == status).map(ExtractedField::getFieldName)
                .toList();
    }

    private static String describe(List<String> invalid, List<String> missing) {
        List<String> parts = new ArrayList<>();
        if (!missing.isEmpty()) {
            parts.add("Missing required fields: " + String.join(", ", missing));
        }
        if (!invalid.isEmpty()) {
            parts.add("Invalid fields: " + String.join(", ", invalid));
        }
        return String.join("; ", parts);
    }
}
