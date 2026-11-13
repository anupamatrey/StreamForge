package com.anupam.claimsai.dto;

import java.util.UUID;

/** Per-file outcome of an upload; {@code fileId} is null when the file was rejected before being stored. */
public record FileUploadResult(String originalFilename, boolean accepted, UUID fileId, String reason) {

    public static FileUploadResult accepted(String filename, UUID fileId) {
        return new FileUploadResult(filename, true, fileId, null);
    }

    public static FileUploadResult rejected(String filename, String reason) {
        return new FileUploadResult(filename, false, null, reason);
    }
}
