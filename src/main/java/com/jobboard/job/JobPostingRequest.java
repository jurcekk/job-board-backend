package com.jobboard.job;

import com.jobboard.common.validation.EuCountry;
import com.jobboard.reference.Skill;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * A whole job, for creating it (POST) and for replacing it (PUT). The description is Markdown, stored as
 * it is; the frontend renders it. @Valid on salary makes the validator look inside that object too.
 */
@ValidJobPosting
public record JobPostingRequest(
        @NotBlank @Size(max = 150) String title,
        @NotBlank @Size(max = 20_000) String description,
        @NotNull WorkMode workMode,
        @NotNull EmploymentType employmentType,
        @NotNull ExperienceLevel experienceLevel,
        @NotNull Long categoryId,
        @Size(max = 20) List<@NotBlank @Size(max = Skill.MAX_NAME_LENGTH) String> skills,
        @NotNull @Valid SalaryRequest salary,
        @Size(max = 100) String city,
        @NotBlank @EuCountry String country,
        @NotNull LocalDate expirationDate) {
}
