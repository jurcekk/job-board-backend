package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 401: we don't know who you are, e.g. a wrong email or password at login. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
