package com.jobboard.talent;

import com.jobboard.common.error.ConflictException;
import com.jobboard.job.JobPosting;
import com.jobboard.user.User;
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

/** A company's invitation to a candidate to apply to one of its jobs. */
@Entity
@Table(name = "talent_invitations")
public class TalentInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_posting_id")
    private JobPosting job;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private String message;

    @Enumerated(EnumType.STRING)
    private InvitationStatus status;

    private Instant createdAt;

    private Instant respondedAt;

    protected TalentInvitation() {
    }

    public TalentInvitation(JobPosting job, User user, String message, Instant now) {
        this.job = job;
        this.user = user;
        this.message = message;
        this.status = InvitationStatus.PENDING;
        this.createdAt = now;
    }

    public void decline(Instant now) {
        if (status != InvitationStatus.PENDING) {
            throw new ConflictException("This invitation has already been answered.");
        }
        status = InvitationStatus.DECLINED;
        respondedAt = now;
    }

    /** The candidate applied to the job. Only a pending invitation changes. */
    public void markApplied(Instant now) {
        if (status == InvitationStatus.PENDING) {
            status = InvitationStatus.APPLIED;
            respondedAt = now;
        }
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

    public String getMessage() {
        return message;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }
}
