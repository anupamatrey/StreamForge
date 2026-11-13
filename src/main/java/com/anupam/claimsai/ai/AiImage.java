package com.anupam.claimsai.ai;

import java.util.UUID;

/** Image handed to a model. {@code filename} is only a hint for stubs; real providers must not send it. */
public record AiImage(UUID fileId, byte[] content, String mimeType, String filename) {
}
