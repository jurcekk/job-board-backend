package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 400: the request is well-formed but can't be carried out, e.g. an expired email link. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
