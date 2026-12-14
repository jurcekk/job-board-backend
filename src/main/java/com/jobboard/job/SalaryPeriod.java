package com.jobboard.job;

import java.math.BigDecimal;

/** What the salary amounts are per: an hour, a month or a year. */
public enum SalaryPeriod {
    HOUR(2080), // 40 hours x 52 weeks
    MONTH(12),
    YEAR(1);

    /** How many of this period make a year. The same factors are in the SQL of V8. */
    private final int perYear;

    SalaryPeriod(int perYear) {
        this.perYear = perYear;
    }

    /** 4,500 a MONTH → 54,000 a year. */
    public BigDecimal toYearly(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(perYear));
    }
}
