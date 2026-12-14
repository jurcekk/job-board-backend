package com.jobboard.savedjob;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;

/**
 * The primary key of saved_jobs: two columns together ("composite key"). A user can save a job once, so
 * (user, job) identifies the row; no separate id column is needed. JPA wants such keys Serializable and
 * comparing by value, which a record gives for free.
 */
@Embeddable
public record SavedJobId(@Column(name = "user_id") Long userId,
                         @Column(name = "job_posting_id") Long jobPostingId) implements Serializable {
}
