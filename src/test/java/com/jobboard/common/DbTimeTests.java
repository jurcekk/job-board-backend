package com.jobboard.common;

import org.junit.jupiter.api.RepeatedTest;

import static org.assertj.core.api.Assertions.assertThat;

/** Meaningful on Linux (CI), where the system clock has nanoseconds; on a Mac it passes either way. */
class DbTimeTests {

    @RepeatedTest(5)
    void timestampsHaveNoMoreThanMicroseconds() {
        assertThat(DbTime.now().getNano() % 1000).isZero();
        assertThat(new MarketTime().marketClock().instant().getNano() % 1000).isZero();
    }
}
