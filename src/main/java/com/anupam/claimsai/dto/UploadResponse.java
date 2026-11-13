package com.anupam.claimsai.dto;

import java.util.List;

public record UploadResponse(List<FileUploadResult> results, List<ClaimFileResponse> files) {
}
