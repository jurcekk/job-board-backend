package com.jobboard.common.validation;

import java.time.LocalDate;

/** Anything with a start and an optional end date. Request records implement it to use {@link ValidDateRange}. */
public interface DateRange {

    LocalDate startDate();

    LocalDate endDate();
}
