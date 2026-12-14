package com.jobboard.application;

import java.time.Instant;

/** One row of a job's applications list, for the company. Applications aren't anonymous (unlike talent search). */
public record ApplicantSummary(Long id, String firstName, String lastName, String headline, ApplicationStatus status,
                               Instant appliedAt) {

    static ApplicantSummary of(JobApplication application) {
        return new ApplicantSummary(
                application.getId(),
                application.getUser().getFirstName(),
                application.getUser().getLastName(),
                application.getUser().getHeadline(),
                application.getStatus(),
                application.getAppliedAt());
    }
}
