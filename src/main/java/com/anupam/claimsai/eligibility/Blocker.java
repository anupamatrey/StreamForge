package com.anupam.claimsai.eligibility;

import java.util.UUID;

/** One reason a claim cannot progress, with the affected file/task so an adjuster can act on it. */
public record Blocker(BlockerCode code, String message, UUID fileId, UUID taskId) {

    /** Rendered into {@code ErrorResponse.details}, e.g. {@code OPEN_REVIEW_TASK taskId=... fileId=...: ...}. */
    public String describe() {
        StringBuilder sb = new StringBuilder(code.name());
        if (taskId != null) {
            sb.append(" taskId=").append(taskId);
        }
        if (fileId != null) {
            sb.append(" fileId=").append(fileId);
        }
        return sb.append(": ").append(message).toString();
    }
}
