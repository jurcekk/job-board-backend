package com.jobboard.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface LoginSessionRepository extends JpaRepository<LoginSession, Long> {

    /**
     * FOR UPDATE, like the email links: two renewals with the same token at the same moment run one after the
     * other, so the second one sees that the token has already been swapped.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LoginSession> findByRefreshTokenHash(String refreshTokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LoginSession> findByPreviousTokenHash(String previousTokenHash);

    /**
     * Checked for every request that carries an access token (see SecurityConfig): the login hasn't ended
     * and the account still exists. One lookup by primary key.
     */
    @Query("""
            select case when count(s) > 0 then true else false end from LoginSession s
            where s.id = :id and s.account.id = :accountId and s.endedAt is null and s.account.deletedAt is null
            """)
    boolean isActive(@Param("id") Long id, @Param("accountId") Long accountId);

    @Modifying
    @Query("update LoginSession s set s.endedAt = :now where s.account.id = :accountId and s.endedAt is null")
    int endAllOfAccount(@Param("accountId") Long accountId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update LoginSession s set s.endedAt = :now
            where s.account.id = :accountId and s.endedAt is null and s.id <> :keepId
            """)
    int endAllOfAccountExcept(@Param("accountId") Long accountId, @Param("keepId") Long keepId,
                              @Param("now") Instant now);

    /** Rows of logins that ended or ran out before {@code cutoff}: nothing can use them any more. */
    @Modifying
    @Query("delete from LoginSession s where s.endedAt < :cutoff or s.expiresAt < :cutoff")
    int deleteFinishedBefore(@Param("cutoff") Instant cutoff);
}
