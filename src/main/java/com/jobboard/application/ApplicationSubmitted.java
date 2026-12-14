package com.jobboard.application;

import java.time.Instant;

/** Published when a user applies (or applies again) to a job. */
public record ApplicationSubmitted(Long jobId, Long userId, Instant at) {
}
