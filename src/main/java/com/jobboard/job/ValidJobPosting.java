package com.jobboard.job;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The rules that need two fields at once: a city for on-site and hybrid jobs, and a salary maximum that
 * isn't below the minimum. Each error is reported on the field to fix ("city", "salary.max").
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = JobPostingValidator.class)
public @interface ValidJobPosting {

    String message() default "invalid job posting";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
