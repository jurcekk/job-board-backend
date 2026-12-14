package com.jobboard.savedjob;

import com.jobboard.job.JobSummary;

import java.time.Instant;

/** A saved job; job.status and job.expirationDate tell whether it can still be applied to. */
public record SavedJobResponse(JobSummary job, Instant savedAt) {

    static SavedJobResponse of(SavedJob saved) {
        return new SavedJobResponse(JobSummary.of(saved.getJob()), saved.getSavedAt());
    }
}
