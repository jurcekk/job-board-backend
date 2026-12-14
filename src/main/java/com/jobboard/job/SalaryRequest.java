package com.jobboard.job;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** {"min": 3000, "max": 4500, "currency": "EUR", "period": "MONTH"}; amounts with at most 2 decimals. */
public record SalaryRequest(
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal min,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal max,
        @NotNull @Pattern(regexp = Salary.EUR, message = "only EUR is supported") String currency,
        @NotNull SalaryPeriod period) {
}
