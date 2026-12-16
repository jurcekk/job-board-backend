package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import com.jobboard.common.DbTime;
import com.jobboard.common.error.UnauthorizedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Starts, renews and ends logins.
 * <p>
 * Why two tokens? A short access token limits the damage if one leaks, but nobody wants to log in every
 * 15 minutes. So the browser also gets a refresh token, which only {@code POST /auth/refresh} accepts, and
 * which buys a new pair. Both live in httpOnly cookies (see {@link AuthCookies}): the page's JavaScript can't
 * read them, so a malicious script can't send them anywhere.
 * <p>
 * Refresh tokens are single-use. If an old one comes back, two parties hold copies of it: the real
 * person and someone who stole it. We can't tell which is which, so the login ends for both.
 */
@Service
public class LoginSessionService {

    static final String ENDED = "Your login has ended. Log in again.";

    /** Finished logins are kept a week, then deleted (see deleteFinishedSessions). */
    static final Duration KEEP_FINISHED_FOR = Duration.ofDays(7);

    private final LoginSessionRepository sessions;
    private final JwtService jwtService;
    private final Duration refreshValidFor;

    public LoginSessionService(LoginSessionRepository sessions, JwtService jwtService, AppProperties app) {
        this.sessions = sessions;
        this.jwtService = jwtService;
        this.refreshValidFor = app.session().validFor();
    }

    /** What the client gets for a new or renewed login. */
    public record Tokens(String accessToken, Duration accessValidFor, String refreshToken, Duration refreshValidFor) {
    }

    @Transactional
    public Tokens start(Account account) {
        Instant now = DbTime.now();
        String refreshToken = AccountTokenService.newToken();
        LoginSession session = sessions.save(new LoginSession(
                account, AccountTokenService.hash(refreshToken), now, now.plus(refreshValidFor)));
        return tokens(session, refreshToken);
    }

    /**
     * Swaps a refresh token for a new pair. noRollbackFor: when an old token comes back, ending the login must
     * be saved even though the caller gets an error.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Tokens refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException(ENDED);
        }
        String hash = AccountTokenService.hash(refreshToken);
        Instant now = DbTime.now();
        Optional<LoginSession> current = sessions.findByRefreshTokenHash(hash);
        if (current.isEmpty()) {
            sessions.findByPreviousTokenHash(hash).ifPresent(copied -> copied.end(now));
            throw new UnauthorizedException(ENDED);
        }
        LoginSession session = current.get();
        if (!session.isUsable(now) || session.getAccount().isDeleted()) {
            throw new UnauthorizedException(ENDED);
        }
        String next = AccountTokenService.newToken();
        session.rotate(AccountTokenService.hash(next), now, now.plus(refreshValidFor));
        return tokens(session, next);
    }

    /** Logging out with the refresh cookie. An unknown or old token ends nothing and isn't an error. */
    @Transactional
    public void end(String refreshToken) {
        String hash = AccountTokenService.hash(refreshToken);
        Instant now = DbTime.now();
        sessions.findByRefreshTokenHash(hash)
                .or(() -> sessions.findByPreviousTokenHash(hash))
                .ifPresent(session -> session.end(now));
    }

    /** Logging out with only an access token, as API tools do. */
    @Transactional
    public void end(Jwt accessToken) {
        Instant now = DbTime.now();
        sessions.findById(sessionId(accessToken)).ifPresent(session -> session.end(now));
    }

    /** After a password reset or when an account closes: every device has to log in again. */
    @Transactional
    public void endAll(Long accountId) {
        sessions.endAllOfAccount(accountId, DbTime.now());
    }

    /** After a password change: other devices have to log in again, this one stays. */
    @Transactional
    public void endAllExcept(Long accountId, Long keepSessionId) {
        sessions.endAllOfAccountExcept(accountId, keepSessionId, DbTime.now());
    }

    /** Daily at 03:15 UTC. Ended and expired logins are useless; a week's delay keeps them for troubleshooting. */
    @Scheduled(cron = "0 15 3 * * *", zone = "UTC")
    @Transactional
    public void deleteFinishedSessions() {
        sessions.deleteFinishedBefore(DbTime.now().minus(KEEP_FINISHED_FOR));
    }

    /** The login an access token belongs to (its "sid" claim). */
    public static Long sessionId(Jwt accessToken) {
        return Long.valueOf(accessToken.getClaimAsString(JwtService.SESSION_CLAIM));
    }

    private Tokens tokens(LoginSession session, String refreshToken) {
        String accessToken = jwtService.createAccessToken(session.getAccount(), session.getId());
        return new Tokens(accessToken, jwtService.validFor(), refreshToken, refreshValidFor);
    }
}
