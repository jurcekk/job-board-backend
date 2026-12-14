package com.jobboard.user;

import com.jobboard.common.validation.DateRange;
import com.jobboard.common.validation.ValidDateRange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Dates are sent as "2024-03-01". Leave endDate out (or null) for a current job. */
@ValidDateRange
public record WorkExperienceRequest(
        @NotBlank @Size(max = 150) String jobTitle,
        @NotBlank @Size(max = 150) String companyName,
        @NotNull @PastOrPresent LocalDate startDate,
        LocalDate endDate,
        @Size(max = 2000) String description) implements DateRange {
}
