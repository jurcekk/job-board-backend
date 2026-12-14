package com.jobboard.user;

import com.jobboard.common.validation.DateRange;
import com.jobboard.common.validation.ValidDateRange;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** endDate may be in the future: an expected graduation date. */
@ValidDateRange
public record EducationRequest(
        @NotBlank @Size(max = 150) String school,
        @Size(max = 150) String degree,
        @Size(max = 150) String fieldOfStudy,
        @NotNull @PastOrPresent LocalDate startDate,
        LocalDate endDate) implements DateRange {
}
