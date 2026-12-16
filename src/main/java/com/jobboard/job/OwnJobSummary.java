package com.jobboard.job;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * A row of the company's own job list: the usual summary plus its applicant counts, which only the company
 * may see. @JsonUnwrapped writes the summary's fields at the top level, next to the counts.
 */
public record OwnJobSummary(@JsonUnwrapped JobSummary job, long applicantCount, long newApplicantCount) {

    static OwnJobSummary of(JobPosting job, ApplicantCount count) {
        return new OwnJobSummary(JobSummary.of(job), count.applicants(), count.newApplicants());
    }
}
