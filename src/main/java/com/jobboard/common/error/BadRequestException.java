package com.jobboard.common.error;

/**
 * Thrown by services when a request is well-formed but can't be carried out, e.g. an expired
 * email link. {@link GlobalExceptionHandler} turns it into "400 Bad Request".
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
