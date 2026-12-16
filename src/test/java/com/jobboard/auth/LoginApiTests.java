package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class LoginApiTests extends ApiTestBase {

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private AccountRepository accounts;

    @Test
    void aVerifiedAccountGetsAToken() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");

        assertThat(login("Anna@Example.com", PASSWORD))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"tokenType": "Bearer", "expiresIn": 900}
                        """);
    }

    @Test
    void theTokenSaysWhoYouAreAndExpiresAfter15Minutes() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        Jwt jwt = jwtDecoder.decode(token);
        Long accountId = accounts.findByEmail("hr@acme.eu").orElseThrow().getId();
        assertThat(jwt.getSubject()).isEqualTo(accountId.toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("COMPANY");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        // Anyone can read a JWT's claims, so nothing personal goes in.
        // "sid" names the login (a row of login_sessions), so logging out can end it at once.
        assertThat(jwt.getClaims()).containsOnlyKeys("sub", "iat", "exp", "role", "sid");
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailGetTheSameAnswer() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");

        assertThat(login("anna@example.com", "wrong-password"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("Wrong email or password.");
        assertThat(login("nobody@example.com", PASSWORD))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().extractingPath("$.detail").isEqualTo("Wrong email or password.");
    }

    @Test
    void anUnverifiedAccountCannotLogIn() {
        registerUser("anna@example.com");

        assertThat(login("anna@example.com", PASSWORD))
                .hasStatus(HttpStatus.FORBIDDEN)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").asString().startsWith("Verify your email address");
    }

    @Test
    void onlySomeoneWithThePasswordLearnsThatTheEmailIsUnverified() {
        registerUser("anna@example.com");

        assertThat(login("anna@example.com", "wrong-password")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aPasswordLongerThan72BytesIsSimplyWrong() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");

        // BCrypt can't handle more than 72 bytes; this must be a 401, not a crash (500).
        assertThat(login("anna@example.com", "č".repeat(50))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsMissingFields() {
        assertThat(postJson("/api/v1/auth/login", "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("email", "password");
    }
}
