package com.jobboard.application;

import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.ConflictException;
import com.jobboard.file.StoredFile;
import com.jobboard.job.JobPosting;
import com.jobboard.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A user's application to a job. The status rules (see {@link ApplicationStatus}) are all in this class,
 * in plain Java, so they can be unit-tested without a database (JobApplicationTests).
 */
@Entity
@Table(name = "job_applications")
public class JobApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_posting_id")
    private JobPosting job;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    /** The CV sent with this application, which may differ from the user's current one. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cv_file_id")
    private StoredFile cv;

    @Column(columnDefinition = "TEXT")
    private String coverLetter;

    @Enumerated(EnumType.STRING)
    private ApplicationStatus status;

    private Instant appliedAt;

    /** When the company first opened it; null until then. */
    private Instant reviewedAt;

    private Instant updatedAt;

    protected JobApplication() {
    }

    public JobApplication(JobPosting job, User user, StoredFile cv, String coverLetter, Instant now) {
        this.job = job;
        this.user = user;
        submit(cv, coverLetter, now);
    }

    /**
     * Applying again: only after withdrawing. The same row goes back to APPLIED, with the CV and cover
     * letter sent this time; for the company it's a fresh application.
     */
    public void reapply(StoredFile cv, String coverLetter, Instant now) {
        if (status != ApplicationStatus.WITHDRAWN) {
            throw new ConflictException("You've already applied to this job.");
        }
        submit(cv, coverLetter, now);
    }

    public void withdraw(Instant now) {
        if (status != ApplicationStatus.APPLIED && status != ApplicationStatus.REVIEWED) {
            throw new ConflictException("Only an application that is still being considered can be withdrawn.");
        }
        status = ApplicationStatus.WITHDRAWN;
        updatedAt = now;
    }

    /** The company opened it. Only the first time changes anything. */
    public void markReviewed(Instant now) {
        if (status == ApplicationStatus.APPLIED) {
            status = ApplicationStatus.REVIEWED;
            reviewedAt = now;
            updatedAt = now;
        }
    }

    /** The company's decision: ACCEPTED or REJECTED, and it may change its mind. */
    public void decide(ApplicationStatus decision, Instant now) {
        if (decision != ApplicationStatus.ACCEPTED && decision != ApplicationStatus.REJECTED) {
            throw new BadRequestException("The status can only be set to ACCEPTED or REJECTED.");
        }
        if (status == ApplicationStatus.WITHDRAWN) {
            throw new ConflictException("The applicant has withdrawn this application.");
        }
        markReviewed(now); // deciding without opening it first still counts as reviewing it
        status = decision;
        updatedAt = now;
    }

    private void submit(StoredFile cv, String coverLetter, Instant now) {
        this.cv = cv;
        this.coverLetter = coverLetter;
        this.status = ApplicationStatus.APPLIED;
        this.appliedAt = now;
        this.reviewedAt = null;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public JobPosting getJob() {
        return job;
    }

    public User getUser() {
        return user;
    }

    public StoredFile getCv() {
        return cv;
    }

    public String getCoverLetter() {
        return coverLetter;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
