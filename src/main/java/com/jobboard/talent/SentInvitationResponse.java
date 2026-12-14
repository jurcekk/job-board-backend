package com.jobboard.talent;

import java.time.Instant;
import java.util.UUID;

/**
 * An invitation as the company sees it. The candidate stays a publicId: a declined invitation reveals
 * nothing. Only when the candidate applies does applicationId lead to the application, with the name.
 */
public record SentInvitationResponse(Long id, Long jobId, String jobTitle, UUID candidatePublicId,
                                     InvitationStatus status, String message, Instant createdAt,
                                     Instant respondedAt, Long applicationId) {

    static SentInvitationResponse of(TalentInvitation invitation, Long applicationId) {
        return new SentInvitationResponse(invitation.getId(), invitation.getJob().getId(),
                invitation.getJob().getTitle(), invitation.getUser().getPublicId(), invitation.getStatus(),
                invitation.getMessage(), invitation.getCreatedAt(), invitation.getRespondedAt(), applicationId);
    }
}
