package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 403: we know who you are, but you may not do this, e.g. log in before verifying your email. */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, message);
    }
}
