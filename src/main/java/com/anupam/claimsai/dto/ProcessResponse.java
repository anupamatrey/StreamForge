package com.anupam.claimsai.dto;

import java.util.UUID;

public record ProcessResponse(UUID claimId, int queuedFiles) {
}
