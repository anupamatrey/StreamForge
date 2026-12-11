package com.anupam.rag;

/** Raised when a grounded answer cannot be produced; the caller must report an error, not raw chunks. */
public class RagException extends RuntimeException {

    public RagException(String message) {
        super(message);
    }

    public RagException(String message, Throwable cause) {
        super(message, cause);
    }
}
