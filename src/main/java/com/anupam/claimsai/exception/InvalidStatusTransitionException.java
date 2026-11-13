package com.anupam.claimsai.exception;

public class InvalidStatusTransitionException extends ConflictException {

    public InvalidStatusTransitionException(String entity, Object from, Object to) {
        super("Invalid " + entity + " status transition: " + from + " -> " + to);
    }
}
