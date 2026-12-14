package com.jobboard.job;

import com.jobboard.common.validation.EuCountry;
import com.jobboard.reference.Skill;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * The query parameters of GET /jobs, e.g. {@code ?q=java&country=DE&skills=Java&skills=Docker&page=0}.
 * Every filter is optional and they all combine (AND). Spring fills the record from the parameters with
 * the same names; a repeated parameter (skills) becomes a list.
 *
 * @param q             words in the title or description
 * @param skills        the job needs ALL of them
 * @param minSalary     the job's salary maximum is at least this, per {@code salaryPeriod} (required with it)
 * @param page          0 = the first page
 * @param size          results per page, 20 if not given
 */
public record JobSearchRequest(
        @Size(max = 100) String q,
        @EuCountry String country,
        @Size(max = 100) String city,
        WorkMode workMode,
        EmploymentType employmentType,
        ExperienceLevel experienceLevel,
        Long categoryId,
        @Size(max = 10) List<@NotBlank @Size(max = Skill.MAX_NAME_LENGTH) String> skills,
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal minSalary,
        SalaryPeriod salaryPeriod,
        Long companyId,
        @Min(0) Integer page,
        @Min(1) @Max(50) Integer size,
        JobSort sort) {

    static final int DEFAULT_SIZE = 20;
}
