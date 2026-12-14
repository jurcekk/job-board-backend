package com.jobboard.auth;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

/** The code behind {@link ValidPassword}. Bean Validation calls isValid for every annotated field. */
public class ValidPasswordValidator implements ConstraintValidator<ValidPassword, String> {

    static final int MIN_LENGTH = 8;

    /** BCrypt only reads the first 72 bytes and Spring Security refuses longer passwords. */
    static final int MAX_BYTES = 72;

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        if (password == null) {
            return true; // "missing" is @NotNull's job, so each rule reports one thing
        }
        if (password.length() < MIN_LENGTH) {
            return reject(context, "must be at least " + MIN_LENGTH + " characters long");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return reject(context, "is too long: at most " + MAX_BYTES + " bytes (letters like é or č count as 2)");
        }
        return true;
    }

    /** Replaces the default message with a specific one. */
    private static boolean reject(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
