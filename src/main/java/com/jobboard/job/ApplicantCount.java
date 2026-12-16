package com.jobboard.job;

/**
 * How many people applied to one job.
 *
 * @param applicants    everyone who applied and hasn't withdrawn
 * @param newApplicants those of them whose application the company hasn't opened yet
 */
public record ApplicantCount(Long jobId, Long applicants, Long newApplicants) {

    static final ApplicantCount NONE = new ApplicantCount(null, 0L, 0L);
}
