package com.jobboard.file;

import com.jobboard.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** An upload we don't accept: empty (400), too big (413) or the wrong format (415). */
public class FileRejectedException extends ApiException {

    FileRejectedException(HttpStatus status, String message) {
        super(status, message);
    }
}
