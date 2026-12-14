package com.jobboard.talent;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {"jobId": 12, "message": "We'd love to hear from you!"}; the job must be the company's own public job. */
public record InviteRequest(@NotNull Long jobId, @Size(max = 1000) String message) {
}
