package com.jobboard.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    /**
     * WHERE token_hash = ? AND type = ? — a reset token can't be used to verify an email, and vice versa.
     * <p>
     * PESSIMISTIC_WRITE adds "FOR UPDATE": the row stays locked until our transaction ends. If the same
     * link is sent twice at the same moment, the second request waits, then sees the token as used.
     * Without the lock, both could read "not used yet" and both succeed.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountToken> findByTokenHashAndType(String tokenHash, TokenType type);

    /**
     * One DELETE statement for all of the account's links. @Modifying: this query changes data, so
     * Spring runs it with executeUpdate() instead of expecting rows back.
     */
    @Modifying
    @Query("delete from AccountToken t where t.account.id = :accountId")
    void deleteAllOfAccount(@Param("accountId") Long accountId);

    /** Deletes the account's unused tokens of one type, so that only the newest link works. */
    void deleteByAccountAndTypeAndUsedAtIsNull(Account account, TokenType type);
}
