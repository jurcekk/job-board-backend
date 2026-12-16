package com.jobboard.job;

import java.util.Collection;
import java.util.Map;

/**
 * Counts applicants per job. Applications belong to the application package, which already depends on this
 * one (an application points to its job). So this package only names what it needs, and the application
 * package provides it (ApplicantCounts): no package cycle.
 */
public interface ApplicantCounter {

    /** Jobs without applicants are missing from the map. */
    Map<Long, ApplicantCount> countByJob(Collection<Long> jobIds);
}
