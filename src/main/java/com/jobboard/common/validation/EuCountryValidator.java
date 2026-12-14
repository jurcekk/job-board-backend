package com.jobboard.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;
import java.util.Set;

public class EuCountryValidator implements ConstraintValidator<EuCountry, String> {

    /** The 27 EU member states. Greece is "GR" in ISO 3166 (the EU itself sometimes writes "EL"). */
    public static final Set<String> EU_COUNTRIES = Set.of(
            "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE",
            "IT", "LV", "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || EU_COUNTRIES.contains(value.strip().toUpperCase(Locale.ROOT));
    }
}
