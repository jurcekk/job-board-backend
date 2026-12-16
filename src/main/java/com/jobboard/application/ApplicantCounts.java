package com.jobboard.application;

import com.jobboard.job.ApplicantCount;
import com.jobboard.job.ApplicantCounter;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The job package's ApplicantCounter, answered with one GROUP BY query. */
@Component
class ApplicantCounts implements ApplicantCounter {

    private final JobApplicationRepository applications;

    ApplicantCounts(JobApplicationRepository applications) {
        this.applications = applications;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ApplicantCount> countByJob(Collection<Long> jobIds) {
        if (jobIds.isEmpty()) {
            return Map.of();
        }
        return applications.countActiveByJob(jobIds).stream()
                .collect(Collectors.toMap(ApplicantCount::jobId, Function.identity()));
    }
}
