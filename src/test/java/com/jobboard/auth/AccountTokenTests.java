package com.jobboard.auth;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** A plain unit test: no Spring, no database, runs in milliseconds. */
class AccountTokenTests {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    private final Account account = new Account("anna@example.com", "hash", Role.USER);

    @Test
    void isUsableBeforeItExpires() {
        AccountToken token = new AccountToken(account, TokenType.EMAIL_VERIFICATION, "hash", NOW.plus(Duration.ofHours(1)));

        assertThat(token.isUsable(NOW)).isTrue();
    }

    @Test
    void isNotUsableOnceExpired() {
        AccountToken token = new AccountToken(account, TokenType.EMAIL_VERIFICATION, "hash", NOW.plus(Duration.ofHours(1)));

        assertThat(token.isUsable(NOW.plus(Duration.ofHours(1)))).isFalse();
    }

    @Test
    void isNotUsableTwice() {
        AccountToken token = new AccountToken(account, TokenType.PASSWORD_RESET, "hash", NOW.plus(Duration.ofHours(1)));

        token.markUsed(NOW);

        assertThat(token.isUsable(NOW)).isFalse();
    }
}
