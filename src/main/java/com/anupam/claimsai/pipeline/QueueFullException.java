package com.anupam.claimsai.pipeline;

public class QueueFullException extends RuntimeException {

    public QueueFullException(String message, Throwable cause) {
        super(message, cause);
    }
}
