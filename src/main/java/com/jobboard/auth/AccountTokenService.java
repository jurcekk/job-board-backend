package com.jobboard.auth;

import com.jobboard.common.DbTime;
import com.jobboard.common.error.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Creates and checks the single-use links we send by email (verify email, reset password).
 * <p>
 * A token is 32 random bytes from SecureRandom, written as 43 URL-safe characters. Only its SHA-256
 * hash goes into the database, so someone who reads the database (a backup, a leak) can't use the
 * links. Unlike passwords, a fast hash is fine: nobody can guess 256 random bits, so there is nothing
 * to slow down. And because the same token always gives the same hash, we can look it up.
 */
@Service
public class AccountTokenService {

    static final String INVALID_LINK = "This link is invalid, has expired or has already been used.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountTokenRepository tokens;

    public AccountTokenService(AccountTokenRepository tokens) {
        this.tokens = tokens;
    }

    /**
     * Creates a new link for the account and returns its token, to be put in the email. Earlier
     * unused links of the same type stop working.
     */
    @Transactional
    public String issue(Account account, TokenType type, Duration validFor) {
        tokens.deleteByAccountAndTypeAndUsedAtIsNull(account, type);
        String token = newToken();
        tokens.save(new AccountToken(account, type, hash(token), DbTime.now().plus(validFor)));
        return token;
    }

    /**
     * Marks the token as used and returns its account. Unknown, expired and used tokens all get
     * the same answer: telling them apart would only help someone guessing tokens.
     */
    @Transactional
    public Account use(String token, TokenType type) {
        Instant now = DbTime.now();
        AccountToken accountToken = tokens.findByTokenHashAndType(hash(token), type)
                .filter(candidate -> candidate.isUsable(now))
                .orElseThrow(() -> new BadRequestException(INVALID_LINK));
        accountToken.markUsed(now);
        return accountToken.getAccount();
    }

    static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 as 64 hex characters, the size of the token_hash column. */
    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime must support SHA-256", e);
        }
    }
}
