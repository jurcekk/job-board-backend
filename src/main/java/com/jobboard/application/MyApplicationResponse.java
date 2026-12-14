package com.jobboard.application;

import com.jobboard.file.FileInfo;
import com.jobboard.job.JobReference;

import java.time.Instant;

/** One of the user's own applications. */
public record MyApplicationResponse(Long id, JobReference job, ApplicationStatus status, String coverLetter,
                                    FileInfo cv, Instant appliedAt, Instant updatedAt) {

    static MyApplicationResponse of(JobApplication application) {
        return new MyApplicationResponse(
                application.getId(),
                JobReference.of(application.getJob()),
                application.getStatus(),
                application.getCoverLetter(),
                FileInfo.of(application.getCv()),
                application.getAppliedAt(),
                application.getUpdatedAt());
    }
}
