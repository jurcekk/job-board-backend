package com.jobboard.auth;

import com.jobboard.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * @DataJpaTest starts only the database part of the app (entities, repositories, Flyway) against the
 * Testcontainers MySQL. Each test runs in a transaction that is rolled back at the end, so tests
 * don't see each other's data.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class AccountRepositoryTests {

    private static final String TOKEN_HASH = "a".repeat(64);

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AccountTokenRepository tokens;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void savesAnAccountAndFindsItByEmail() {
        accounts.save(new Account("anna@example.com", "hash", Role.USER));
        flushAndClear();

        Account found = accounts.findByEmail("anna@example.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getRole()).isEqualTo(Role.USER);
        assertThat(found.isEmailVerified()).isFalse();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
        assertThat(accounts.existsByEmail("anna@example.com")).isTrue();
        assertThat(accounts.existsByEmail("nobody@example.com")).isFalse();
    }

    @Test
    void rejectsASecondAccountWithTheSameEmail() {
        accounts.saveAndFlush(new Account("anna@example.com", "hash", Role.USER));

        assertThatThrownBy(() -> accounts.saveAndFlush(new Account("anna@example.com", "other", Role.COMPANY)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsATokenOnlyWithItsOwnType() {
        Account account = accounts.save(new Account("anna@example.com", "hash", Role.USER));
        tokens.save(new AccountToken(account, TokenType.EMAIL_VERIFICATION, TOKEN_HASH, Instant.now().plus(Duration.ofHours(24))));
        flushAndClear();

        assertThat(tokens.findByTokenHashAndType(TOKEN_HASH, TokenType.EMAIL_VERIFICATION)).isPresent();
        assertThat(tokens.findByTokenHashAndType(TOKEN_HASH, TokenType.PASSWORD_RESET)).isEmpty();
    }

    /**
     * flush: send the pending INSERTs/UPDATEs to MySQL now.
     * clear: forget the objects JPA keeps in memory, so the next read really queries MySQL.
     */
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
