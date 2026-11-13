package com.anupam.claimsai.pipeline;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DocType;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.DocumentValidationStatus;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Persists a document result atomically; reprocessing replaces the previous extraction and fields. */
@Component
public class DocumentResultWriter {

    private final DocumentExtractionRepository extractions;
    private final ExtractedFieldRepository fields;
    private final ClaimFileRepository files;

    public DocumentResultWriter(DocumentExtractionRepository extractions, ExtractedFieldRepository fields,
                                ClaimFileRepository files) {
        this.extractions = extractions;
        this.fields = fields;
        this.files = files;
    }

    @Transactional
    public DocumentExtraction write(ClaimFile file, DocumentExtraction extraction, DocType docType,
                                    Double docTypeConfidence, List<ExtractedField> newFields) {
        UUID fileId = file.getId();
        extractions.findByFileId(fileId).ifPresent(old -> {
            fields.deleteAll(fields.findByDocumentId(old.getId()));
            extractions.delete(old);
            extractions.flush();
        });
        extraction.setFileId(fileId);
        DocumentExtraction saved = extractions.save(extraction);
        newFields.forEach(f -> f.setDocumentId(saved.getId()));
        fields.saveAll(newFields);

        ClaimFile managed = files.findById(fileId).orElseThrow();
        managed.setDocType(docType);
        managed.setDocTypeConfidence(docTypeConfidence == null ? null
                : java.math.BigDecimal.valueOf(docTypeConfidence).setScale(3, java.math.RoundingMode.HALF_UP));
        files.save(managed);
        return saved;
    }

    public static DocumentExtraction newExtraction(UUID runId, Integer pages, boolean ocr, String text,
                                                   DocumentValidationStatus status) {
        DocumentExtraction e = new DocumentExtraction();
        e.setRunId(runId);
        e.setPageCount(pages);
        e.setOcrUsed(ocr);
        e.setFullText(text);
        e.setValidationStatus(status);
        return e;
    }
}
