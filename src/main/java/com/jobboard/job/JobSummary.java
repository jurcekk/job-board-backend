package com.jobboard.job;

import com.jobboard.company.CompanySummary;
import com.jobboard.reference.ReferenceItem;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of a job list: enough to decide whether to open the job, without its (possibly long)
 * description or its skills.
 */
public record JobSummary(Long id, CompanySummary company, String title, WorkMode workMode,
                         EmploymentType employmentType, ExperienceLevel experienceLevel, ReferenceItem category,
                         Salary salary, String city, String country, JobStatus status, LocalDate expirationDate,
                         Instant publishedAt) {

    public static JobSummary of(JobPosting job) {
        return new JobSummary(
                job.getId(),
                CompanySummary.of(job.getCompany()),
                job.getTitle(),
                job.getWorkMode(),
                job.getEmploymentType(),
                job.getExperienceLevel(),
                ReferenceItem.of(job.getCategory()),
                job.getSalary(),
                job.getCity(),
                job.getCountry(),
                job.getStatus(),
                job.getExpirationDate(),
                job.getPublishedAt());
    }
}
