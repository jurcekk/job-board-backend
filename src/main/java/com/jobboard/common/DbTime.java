package com.jobboard.common;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Timestamps exactly as precise as the database keeps them. A DATETIME(6) column stores microseconds,
 * but Instant.now() gives nanoseconds on Linux (microseconds on macOS). Without cutting, the response
 * right after a save would show ...13.658186169Z and every later read ...13.658186Z: a test that passed
 * on a Mac failed in CI.
 */
public final class DbTime {

    public static final Duration PRECISION = Duration.of(1, ChronoUnit.MICROS);

    private DbTime() {
    }

    public static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
