package com.anupam.claimsai.controller;

import java.util.UUID;

import com.anupam.claimsai.dto.ClaimFileResponse;
import com.anupam.claimsai.dto.ProcessResponse;
import com.anupam.claimsai.pipeline.PipelineService;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.service.FileUploadService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final FileUploadService fileUploadService;
    private final PipelineService pipelineService;

    public FileController(FileUploadService fileUploadService, PipelineService pipelineService) {
        this.fileUploadService = fileUploadService;
        this.pipelineService = pipelineService;
    }

    @PostMapping("/{fileId}/retry")
    public ResponseEntity<ProcessResponse> retry(@PathVariable UUID fileId) {
        UUID claimId = pipelineService.retryFile(fileId);
        return ResponseEntity.accepted().body(new ProcessResponse(claimId, 1));
    }

    @GetMapping("/{fileId}")
    public ClaimFileResponse get(@PathVariable UUID fileId) {
        return fileUploadService.get(fileId);
    }

    @GetMapping("/{fileId}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable UUID fileId) {
        ClaimFile file = fileUploadService.getEntity(fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getMimeType()))
                .contentLength(file.getSizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.getOriginalFilename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(fileUploadService.openContent(file)));
    }
}
