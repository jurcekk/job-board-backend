package com.jobboard.savedjob;

import com.jobboard.job.JobPosting;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A job on a user's list. Not a plain @ManyToMany between users and jobs (like a user's skills): this
 * link has a column of its own, saved_at, so it needs to be an entity.
 */
@Entity
@Table(name = "saved_jobs")
public class SavedJob {

    @EmbeddedId
    private SavedJobId id;

    /**
     * The job, for reading only. The key above already holds job_posting_id, and a column can only be
     * written by one field, so this one is insertable = false, updatable = false.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_posting_id", insertable = false, updatable = false)
    private JobPosting job;

    private Instant savedAt;

    protected SavedJob() {
    }

    public SavedJob(SavedJobId id, Instant savedAt) {
        this.id = id;
        this.savedAt = savedAt;
    }

    public SavedJobId getId() {
        return id;
    }

    public JobPosting getJob() {
        return job;
    }

    public Instant getSavedAt() {
        return savedAt;
    }
}
