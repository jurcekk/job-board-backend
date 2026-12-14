package com.jobboard.common.error;

/** One invalid field in a 400 response, e.g. {"field": "email", "message": "must be a well-formed email address"}. */
public record FieldErrorDetail(String field, String message) {
}
