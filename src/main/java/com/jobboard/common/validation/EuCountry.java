package com.jobboard.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The ISO 3166 alpha-2 code of one of the 27 EU member states, e.g. "DE" or "si" (any case).
 * null is allowed: add @NotNull where the country is required.
 */
@Documented
@Constraint(validatedBy = EuCountryValidator.class)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface EuCountry {

    String message() default "must be the two-letter code of an EU country, e.g. DE";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
