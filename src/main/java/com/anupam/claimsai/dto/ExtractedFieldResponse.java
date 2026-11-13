package com.anupam.claimsai.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FieldReviewStatus;
import com.anupam.claimsai.entity.FieldValidationStatus;

public record ExtractedFieldResponse(UUID id, UUID documentId, String fieldName, String rawValue,
                                     String normalizedValue, BigDecimal confidence, Integer pageNumber,
                                     FieldValidationStatus validationStatus, FieldReviewStatus reviewStatus,
                                     String correctedValue) {

    public static ExtractedFieldResponse from(ExtractedField f) {
        return new ExtractedFieldResponse(f.getId(), f.getDocumentId(), f.getFieldName(), f.getRawValue(),
                f.getNormalizedValue(), f.getConfidence(), f.getPageNumber(), f.getValidationStatus(),
                f.getReviewStatus(), f.getCorrectedValue());
    }
}
