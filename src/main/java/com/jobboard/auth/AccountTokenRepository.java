package com.jobboard.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    /** WHERE token_hash = ? AND type = ? — a reset token can't be used to verify an email, and vice versa. */
    Optional<AccountToken> findByTokenHashAndType(String tokenHash, TokenType type);

    /** Deletes the account's unused tokens of one type, so that only the newest link works. */
    void deleteByAccountAndTypeAndUsedAtIsNull(Account account, TokenType type);
}
