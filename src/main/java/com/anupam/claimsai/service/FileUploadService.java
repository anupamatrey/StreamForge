package com.anupam.claimsai.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.anupam.claimsai.dto.ClaimFileResponse;
import com.anupam.claimsai.dto.FileUploadResult;
import com.anupam.claimsai.dto.UploadResponse;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.pipeline.PipelineService;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.storage.FileStorageService;
import com.anupam.claimsai.storage.StorageException;
import com.anupam.claimsai.util.HashUtil;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileUploadService {

    private static final Logger log = LoggerFactory.getLogger(FileUploadService.class);

    private static final Set<String> DOCUMENT_MIME_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain");

    private static final Set<ClaimStatus> CLOSED_STATUSES = Set.of(
            ClaimStatus.SENT_TO_CLAIM_SYSTEM, ClaimStatus.CLOSED);

    private final ClaimService claimService;
    private final ClaimFileRepository files;
    private final FileStorageService storage;
    private final PipelineService pipeline;
    private final Tika tika = new Tika();

    public FileUploadService(ClaimService claimService, ClaimFileRepository files, FileStorageService storage,
                             PipelineService pipeline) {
        this.pipeline = pipeline;
        this.claimService = claimService;
        this.files = files;
        this.storage = storage;
    }

    public UploadResponse upload(UUID claimId, List<MultipartFile> uploads, String uploadedBy) {
        Claim claim = claimService.getEntity(claimId);
        if (CLOSED_STATUSES.contains(claim.getStatus())) {
            throw new ConflictException("Claim is " + claim.getStatus() + " and no longer accepts files");
        }
        List<FileUploadResult> results = new ArrayList<>();
        List<ClaimFileResponse> saved = new ArrayList<>();
        for (MultipartFile upload : uploads) {
            String name = displayName(upload);
            try {
                ClaimFile file = acceptOne(claimId, upload, name, uploadedBy);
                if (file == null) {
                    results.add(FileUploadResult.rejected(name, "Duplicate file already uploaded for this claim"));
                } else {
                    results.add(FileUploadResult.accepted(name, file.getId()));
                    saved.add(ClaimFileResponse.from(queueFile(file)));
                }
            } catch (UnsupportedFileException e) {
                results.add(FileUploadResult.rejected(name, e.getMessage()));
            } catch (IOException | StorageException e) {
                log.error("Failed to store upload for claim {}", claimId, e);
                results.add(FileUploadResult.rejected(name, "Could not store file"));
            }
        }
        return new UploadResponse(results, saved);
    }

    /** Queues files for processing; an upload never fails because queuing did. Returns the current state. */
    private ClaimFile queueFile(ClaimFile file) {
        try {
            pipeline.submit(file);
            return files.findById(file.getId()).orElse(file);
        } catch (RuntimeException e) {
            log.error("Could not queue file {}", file.getId(), e);
            return file;
        }
    }

    @Transactional(readOnly = true)
    public Page<ClaimFileResponse> listForClaim(UUID claimId, Pageable pageable) {
        claimService.getEntity(claimId);
        return files.findByClaimId(claimId, pageable).map(ClaimFileResponse::from);
    }

    @Transactional(readOnly = true)
    public ClaimFileResponse get(UUID fileId) {
        return ClaimFileResponse.from(getEntity(fileId));
    }

    public ClaimFile getEntity(UUID fileId) {
        return files.findById(fileId).orElseThrow(() -> new NotFoundException("File not found: " + fileId));
    }

    public InputStream openContent(ClaimFile file) {
        return storage.open(file.getStorageKey());
    }

    /** Returns the saved file, or null when it is an exact duplicate (same SHA-256) within the claim. */
    private ClaimFile acceptOne(UUID claimId, MultipartFile upload, String name, String uploadedBy)
            throws IOException {
        if (upload.isEmpty()) {
            throw new UnsupportedFileException("File is empty");
        }
        String mime;
        String sha256;
        try (InputStream in = upload.getInputStream()) {
            mime = tika.detect(in, name);
        }
        FileKind kind = kindOf(mime);
        try (InputStream in = upload.getInputStream()) {
            sha256 = HashUtil.sha256Hex(in);
        }
        if (files.existsByClaimIdAndSha256(claimId, sha256)) {
            return null;
        }

        String key;
        try (InputStream in = upload.getInputStream()) {
            key = storage.store(claimId, UUID.randomUUID(), name, in);
        }
        ClaimFile file = new ClaimFile();
        file.setClaimId(claimId);
        file.setFileKind(kind);
        file.setOriginalFilename(name);
        file.setMimeType(mime);
        file.setSizeBytes(upload.getSize());
        file.setSha256(sha256);
        file.setStorageKey(key);
        file.setUploadedBy(uploadedBy);
        try {
            return files.save(file);
        } catch (DataIntegrityViolationException e) {
            storage.delete(key);
            return null;
        }
    }

    static FileKind kindOf(String mime) {
        if (mime.startsWith("image/")) {
            return FileKind.IMAGE;
        }
        if (DOCUMENT_MIME_TYPES.contains(mime)) {
            return FileKind.DOCUMENT;
        }
        throw new UnsupportedFileException("Unsupported file type: " + mime);
    }

    private static String displayName(MultipartFile upload) {
        String name = upload.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return "unnamed";
        }
        // Strip any client-supplied directory components.
        return name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
    }

    static class UnsupportedFileException extends RuntimeException {
        UnsupportedFileException(String message) {
            super(message);
        }
    }
}
