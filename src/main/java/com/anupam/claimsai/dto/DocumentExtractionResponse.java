package com.anupam.claimsai.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.DocumentValidationStatus;

public record DocumentExtractionResponse(UUID id, UUID fileId, Integer pageCount, boolean ocrUsed, String language,
                                         DocumentValidationStatus validationStatus, Instant createdAt,
                                         List<ExtractedFieldResponse> fields) {

    public static DocumentExtractionResponse from(DocumentExtraction d, List<ExtractedFieldResponse> fields) {
        return new DocumentExtractionResponse(d.getId(), d.getFileId(), d.getPageCount(), d.isOcrUsed(),
                d.getLanguage(), d.getValidationStatus(), d.getCreatedAt(), fields);
    }
}
