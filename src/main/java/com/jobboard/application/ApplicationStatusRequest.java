package com.jobboard.application;

import jakarta.validation.constraints.NotNull;

/** {"status": "ACCEPTED"} or {"status": "REJECTED"}. */
public record ApplicationStatusRequest(@NotNull ApplicationStatus status) {
}
