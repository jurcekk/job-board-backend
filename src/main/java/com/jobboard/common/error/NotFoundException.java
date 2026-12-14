package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 404: the thing asked for doesn't exist (or the caller may not know that it does). */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
