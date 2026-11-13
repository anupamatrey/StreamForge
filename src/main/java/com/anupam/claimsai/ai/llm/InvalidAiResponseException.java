package com.anupam.claimsai.ai.llm;

import com.anupam.claimsai.ai.AiException;

/** The model replied, but not with JSON that matches the expected shape. The message is safe to show the model. */
public class InvalidAiResponseException extends AiException {

    public InvalidAiResponseException(String message) {
        super(message);
    }

    public InvalidAiResponseException(String message, Throwable cause) {
        super(message, cause);
    }

    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new InvalidAiResponseException(message);
        }
    }

    public static void requireConfidence(Double confidence, String field) {
        require(confidence != null && confidence >= 0.0 && confidence <= 1.0,
                field + " must be a number between 0 and 1");
    }
}
