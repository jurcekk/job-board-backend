package com.jobboard.common.error;

/**
 * Thrown by services when a request clashes with data that already exists, e.g. an email that is
 * already registered. {@link GlobalExceptionHandler} turns it into "409 Conflict".
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
