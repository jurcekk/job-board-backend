package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/**
 * The parent of our own exceptions: each one knows its HTTP status, and the message becomes the
 * "detail" of the error response. {@link GlobalExceptionHandler} handles all of them in one place.
 * <p>
 * "abstract": you can't throw an ApiException itself, only one of its subclasses (NotFoundException, ...),
 * so the code that throws says what went wrong.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
