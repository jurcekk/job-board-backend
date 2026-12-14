package com.jobboard.application;

import com.jobboard.company.CompanySummary;
import com.jobboard.job.JobPosting;

/**
 * The job an application is for, as the applicant sees it. A deleted job keeps only its company:
 * removed = true, and the frontend shows "Job removed".
 */
public record AppliedJob(Long id, String title, CompanySummary company, boolean removed) {

    static AppliedJob of(JobPosting job) {
        if (job.getDeletedAt() != null) {
            return new AppliedJob(null, null, CompanySummary.of(job.getCompany()), true);
        }
        return new AppliedJob(job.getId(), job.getTitle(), CompanySummary.of(job.getCompany()), false);
    }
}
