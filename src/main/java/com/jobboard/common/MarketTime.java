package com.jobboard.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * The job market is EU-wide, so "today" (for expiration dates) means today in Brussels (CET/CEST), for
 * everyone, wherever the server runs. Code asks the injected Clock instead of calling LocalDate.now():
 * one place decides the time zone, and a test could swap in a fixed clock.
 */
@Configuration
public class MarketTime {

    public static final ZoneId ZONE = ZoneId.of("Europe/Brussels");

    /** Ticks in whole microseconds, like the database (see DbTime). */
    @Bean
    Clock marketClock() {
        return Clock.tick(Clock.system(ZONE), DbTime.PRECISION);
    }
}
