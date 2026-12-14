package com.jobboard.auth;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit tests for the token helpers: no Spring, no database. */
class AccountTokenServiceTests {

    @Test
    void tokensAreLongRandomAndSafeInAUrl() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String token = AccountTokenService.newToken();
            assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
            seen.add(token);
        }
        assertThat(seen).hasSize(1000); // no repeats
    }

    @Test
    void hashIsStandardSha256InHex() {
        // The official SHA-256 test vector for "abc".
        assertThat(AccountTokenService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void theSameTokenAlwaysGivesTheSameHash() {
        String token = AccountTokenService.newToken();
        assertThat(AccountTokenService.hash(token))
                .isEqualTo(AccountTokenService.hash(token))
                .hasSize(64);
    }
}
