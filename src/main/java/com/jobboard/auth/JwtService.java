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
 * This is why the server doesn't need to store logins ("stateless"): the token proves itself.
 */
@Service
public class JwtService {

    /** The claim that holds the account's role; SecurityConfig reads it back. */
    static final String ROLE_CLAIM = "role";

    private final JwtEncoder encoder;
    private final Duration validFor;

    public JwtService(JwtEncoder encoder, AppProperties app) {
        this.encoder = encoder;
        this.validFor = app.jwt().validFor();
    }

    public String createAccessToken(Account account) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(account.getId().toString())   // "sub": who this token belongs to
                .issuedAt(now)                          // "iat"
                .expiresAt(now.plus(validFor))          // "exp": refused after this moment
                .claim(ROLE_CLAIM, account.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Duration validFor() {
        return validFor;
    }
}
