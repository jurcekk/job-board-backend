package com.jobboard.application;

import com.jobboard.file.FileInfo;
import com.jobboard.user.User;

import java.time.Instant;

/**
 * One application as the company sees it: who applied and how to reach them, the cover letter, and
 * the CV (download it from cvUrl).
 */
public record ApplicationDetails(Long id, Long jobId, String jobTitle, Applicant applicant, String coverLetter,
                                 FileInfo cv, String cvUrl, ApplicationStatus status, Instant appliedAt,
                                 Instant reviewedAt, Instant updatedAt) {

    public record Applicant(String firstName, String lastName, String email, String phone, String headline,
                            String city, String country) {

        static Applicant of(User user) {
            return new Applicant(user.getFirstName(), user.getLastName(), user.getAccount().getEmail(),
                    user.getPhone(), user.getHeadline(), user.getCity(), user.getCountry());
        }
    }

    static ApplicationDetails of(JobApplication application) {
        return new ApplicationDetails(
                application.getId(),
                application.getJob().getId(),
                application.getJob().getTitle(),
                Applicant.of(application.getUser()),
                application.getCoverLetter(),
                FileInfo.of(application.getCv()),
                "/api/v1/applications/" + application.getId() + "/cv",
                application.getStatus(),
                application.getAppliedAt(),
                application.getReviewedAt(),
                application.getUpdatedAt());
    }
}
