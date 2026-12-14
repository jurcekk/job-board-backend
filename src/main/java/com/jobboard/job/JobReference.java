package com.jobboard.job;

import com.jobboard.company.CompanySummary;

/**
 * A job as a job seeker sees it inside their applications and invitations. A deleted job keeps only its
 * company: removed = true, and the frontend shows "Job removed".
 */
public record JobReference(Long id, String title, CompanySummary company, boolean removed) {

    public static JobReference of(JobPosting job) {
        if (job.getDeletedAt() != null) {
            return new JobReference(null, null, CompanySummary.of(job.getCompany()), true);
        }
        return new JobReference(job.getId(), job.getTitle(), CompanySummary.of(job.getCompany()), false);
    }
}
