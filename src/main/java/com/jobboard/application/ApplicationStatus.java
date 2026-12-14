package com.jobboard.application;

/**
 * <pre>
 *   APPLIED ──company opens it──▶ REVIEWED ──company decides──▶ ACCEPTED ◀──▶ REJECTED
 *      │                             │
 *      └──────── user withdraws ─────┴──▶ WITHDRAWN ──user applies again──▶ APPLIED
 * </pre>
 * The company may switch between ACCEPTED and REJECTED; only the user can bring back a WITHDRAWN one.
 */
public enum ApplicationStatus {
    APPLIED,
    REVIEWED,
    ACCEPTED,
    REJECTED,
    WITHDRAWN
}
