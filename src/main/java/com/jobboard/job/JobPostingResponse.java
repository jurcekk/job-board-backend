package com.jobboard.job;

import com.jobboard.company.CompanySummary;
import com.jobboard.reference.ReferenceItem;
import com.jobboard.reference.Skill;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** A whole job, with its company, category and skills spelled out. Skills are sorted by name. */
public record JobPostingResponse(Long id, CompanySummary company, String title, String description,
                                 WorkMode workMode, EmploymentType employmentType, ExperienceLevel experienceLevel,
                                 ReferenceItem category, List<String> skills, Salary salary, String city,
                                 String country, JobStatus status, LocalDate expirationDate, Instant publishedAt,
                                 Instant createdAt, Instant updatedAt) {

    /** Call inside a transaction: the company, category and skills are loaded lazily. */
    static JobPostingResponse of(JobPosting job) {
        return new JobPostingResponse(
                job.getId(),
                CompanySummary.of(job.getCompany()),
                job.getTitle(),
                job.getDescription(),
                job.getWorkMode(),
                job.getEmploymentType(),
                job.getExperienceLevel(),
                ReferenceItem.of(job.getCategory()),
                job.getSkills().stream().map(Skill::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList(),
                job.getSalary(),
                job.getCity(),
                job.getCountry(),
                job.getStatus(),
                job.getExpirationDate(),
                job.getPublishedAt(),
                job.getCreatedAt(),
                job.getUpdatedAt());
    }
}
