package com.anupam.claimsai.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DocType;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;

public record ClaimFileResponse(UUID id, UUID claimId, FileKind fileKind, DocType docType,
                                BigDecimal docTypeConfidence, String originalFilename, String mimeType,
                                long sizeBytes, String sha256, FileStatus status, String rejectionReason,
                                Instant uploadedAt) {

    public static ClaimFileResponse from(ClaimFile f) {
        return new ClaimFileResponse(f.getId(), f.getClaimId(), f.getFileKind(), f.getDocType(),
                f.getDocTypeConfidence(), f.getOriginalFilename(), f.getMimeType(), f.getSizeBytes(),
                f.getSha256(), f.getStatus(), f.getRejectionReason(), f.getUploadedAt());
    }
}
