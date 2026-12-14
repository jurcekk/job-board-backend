package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 409: the request clashes with data that already exists, e.g. an email that is already registered. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
