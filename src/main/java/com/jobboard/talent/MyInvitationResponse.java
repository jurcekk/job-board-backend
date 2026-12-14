package com.jobboard.talent;

import com.jobboard.job.JobReference;

import java.time.Instant;

/** An invitation as the candidate sees it. */
public record MyInvitationResponse(Long id, JobReference job, String message, InvitationStatus status,
                                   Instant createdAt, Instant respondedAt) {

    static MyInvitationResponse of(TalentInvitation invitation) {
        return new MyInvitationResponse(invitation.getId(), JobReference.of(invitation.getJob()),
                invitation.getMessage(), invitation.getStatus(), invitation.getCreatedAt(),
                invitation.getRespondedAt());
    }
}
