package com.jobboard.job;

/**
 * The life of a job posting, a small "state machine":
 * <pre>
 *   DRAFT ──publish──▶ PUBLISHED ──close──▶ CLOSED
 *                          ▲                  │
 *                          └─────publish──────┘   (reopen)
 * </pre>
 * Deleting is separate (deleted_at) and possible from any state. "Expired" isn't a state either: a
 * PUBLISHED job whose expiration date has passed is simply no longer shown.
 */
public enum JobStatus {
    DRAFT,
    PUBLISHED,
    CLOSED
}
