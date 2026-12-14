package com.jobboard.job;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.math.BigDecimal;

/**
 * A salary range, e.g. 3,000–4,500 EUR per month. A "value object": it has no id of its own and is only
 * ever replaced as a whole. @Embeddable stores its fields as columns of the job's own table (salary_min,
 * salary_max, ...), so there is no salaries table and no join.
 * <p>
 * BigDecimal, never double, for money: a double can't hold 0.1 exactly, BigDecimal can.
 */
@Embeddable
public record Salary(
        @Column(name = "salary_min") BigDecimal min,
        @Column(name = "salary_max") BigDecimal max,
        @Column(name = "salary_currency") String currency,
        @Enumerated(EnumType.STRING) @Column(name = "salary_period") SalaryPeriod period) {

    /** The only currency for now (the plan's EU market uses EUR). */
    public static final String EUR = "EUR";
}
