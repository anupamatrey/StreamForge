package com.anupam.claimsai.pipeline;

import java.util.UUID;

import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.repository.ClaimFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FileStatusService {

    private final ClaimFileRepository files;

    public FileStatusService(ClaimFileRepository files) {
        this.files = files;
    }

    /** Applies a validated transition; {@code reason} is stored as rejection_reason (null clears it). */
    @Transactional
    public ClaimFile transition(UUID fileId, FileStatus to, String reason) {
        ClaimFile file = files.findByIdForUpdate(fileId)
                .orElseThrow(() -> new NotFoundException("File not found: " + fileId));
        FileStatusTransitions.assertAllowed(file.getStatus(), to);
        file.setStatus(to);
        file.setRejectionReason(reason);
        return files.save(file);
    }
}
