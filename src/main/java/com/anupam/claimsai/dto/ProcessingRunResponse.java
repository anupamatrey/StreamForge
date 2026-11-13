package com.anupam.claimsai.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.RunStatus;

public record ProcessingRunResponse(UUID id, UUID claimId, UUID fileId, ProcessingStage stage, String modelProvider,
                                    String modelName, String promptVersion, RunStatus status, String errorMessage,
                                    Map<String, Object> usage, Instant startedAt, Instant finishedAt) {

    public static ProcessingRunResponse from(ProcessingRun r) {
        return new ProcessingRunResponse(r.getId(), r.getClaimId(), r.getFileId(), r.getStage(),
                r.getModelProvider(), r.getModelName(), r.getPromptVersion(), r.getStatus(), r.getErrorMessage(),
                r.getUsage(), r.getStartedAt(), r.getFinishedAt());
    }
}
