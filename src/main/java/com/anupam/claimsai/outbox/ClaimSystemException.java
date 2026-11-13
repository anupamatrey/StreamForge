package com.anupam.claimsai.outbox;

/** Thrown when the external claim system call fails; the outbox worker retries with backoff. */
public class ClaimSystemException extends RuntimeException {

    public ClaimSystemException(String message) {
        super(message);
    }

    public ClaimSystemException(String message, Throwable cause) {
        super(message, cause);
    }
}
