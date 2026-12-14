package com.jobboard.common.error;

import org.springframework.http.HttpStatus;

/** 429 Too Many Requests: a limit was reached; the same request will work again later. */
public class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
