package com.jobboard.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A class-level rule: it goes on the whole record, because it compares two of its fields. The error is
 * reported on the "endDate" field, so the client sees it next to the field that is wrong.
 */
@Documented
@Constraint(validatedBy = DateRangeValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDateRange {

    String message() default "must not be before the start date";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
