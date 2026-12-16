package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Creates the access token a client gets at login: a JWT (JSON Web Token). It has three parts,
 * separated by dots: a header, the "claims" (who this is, until when it is valid) and a signature.
 * <p>
 * Anyone can read the claims (they are only Base64-encoded, not encrypted), so a JWT never holds
 * secrets. But only we can produce a valid signature, because only we know the key. If someone
 * changes a claim, e.g. their role, the signature no longer matches and the token is refused.
 * <p>
 * The token also names its login ("sid"), and SecurityConfig checks on every request that this login hasn't
 * ended. That one lookup is what makes logging out, or changing the password, take effect at once.
 */
@Service
public class JwtService {

    /** The claim that holds the account's role; SecurityConfig reads it back. */
    static final String ROLE_CLAIM = "role";

    /** The claim that names the login this token belongs to (a row of login_sessions). */
    static final String SESSION_CLAIM = "sid";

    private final JwtEncoder encoder;
    private final Duration validFor;

    public JwtService(JwtEncoder encoder, AppProperties app) {
        this.encoder = encoder;
        this.validFor = app.jwt().validFor();
    }

    public String createAccessToken(Account account, Long sessionId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(account.getId().toString())   // "sub": who this token belongs to
                .issuedAt(now)                          // "iat"
                .expiresAt(now.plus(validFor))          // "exp": refused after this moment
                .claim(ROLE_CLAIM, account.getRole().name())
                .claim(SESSION_CLAIM, sessionId.toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Duration validFor() {
        return validFor;
    }
}
