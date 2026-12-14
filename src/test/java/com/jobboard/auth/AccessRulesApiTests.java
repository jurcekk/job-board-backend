package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/** Who gets into /users/me and /companies/me, and what everyone else gets back. */
class AccessRulesApiTests extends ApiTestBase {

    private static final String USERS_ME = "/api/v1/users/me";
    private static final String COMPANIES_ME = "/api/v1/companies/me";

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aUserSeesTheirOwnProfile() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(getWithToken(USERS_ME, token))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "anna@example.com", "firstName": "Anna", "lastName": "Novak"}
                        """);
    }

    @Test
    void aCompanySeesItsOwnProfile() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(getWithToken(COMPANIES_ME, token))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "hr@acme.eu", "name": "Acme"}
                        """);
    }

    @Test
    void eachRoleIsKeptOutOfTheOtherRolesPages() {
        String userToken = accessTokenOfNewUser("anna@example.com");
        String companyToken = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(getWithToken(COMPANIES_ME, userToken))
                .hasStatus(HttpStatus.FORBIDDEN)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("Your account can't use this endpoint.");
        assertThat(getWithToken(USERS_ME, companyToken)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void noTokenGets401InTheUsualErrorFormat() {
        assertThat(mvc.get().uri(USERS_ME))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").asString().startsWith("Log in first");
    }

    @Test
    void aMadeUpTokenGets401() {
        assertThat(getWithToken(USERS_ME, "not-a-real-token")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anExpiredTokenGets401() {
        Long id = idOfNewVerifiedUser("anna@example.com");
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        String expired = sign(jwtEncoder, id, "USER", twoHoursAgo, twoHoursAgo.plus(Duration.ofHours(1)));

        MvcTestResult result = getWithToken(USERS_ME, expired).exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        // The standard header for bearer tokens says why the token was refused.
        assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE))
                .startsWith("Bearer").contains("invalid_token").contains("expired");
    }

    @Test
    void aTokenSignedWithAnotherSecretGets401() {
        Long id = idOfNewVerifiedUser("anna@example.com");
        JwtEncoder forger = NimbusJwtEncoder
                .withSecretKey(new SecretKeySpec(
                        "a-different-secret-that-is-at-least-32-characters".getBytes(StandardCharsets.UTF_8),
                        "HmacSHA256"))
                .algorithm(MacAlgorithm.HS256)
                .build();
        String forged = sign(forger, id, "USER", Instant.now(), Instant.now().plus(Duration.ofHours(1)));

        assertThat(getWithToken(USERS_ME, forged)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void changingTheRoleInsideARealTokenBreaksItsSignature() {
        String token = accessTokenOfNewUser("anna@example.com");

        // A JWT is header.claims.signature. Rewrite the claims to say COMPANY; keep the old signature.
        String[] parts = token.split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String promoted = claims.replace("\"role\":\"USER\"", "\"role\":\"COMPANY\"");
        assertThat(promoted).isNotEqualTo(claims);
        String tampered = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(promoted.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThat(getWithToken(COMPANIES_ME, tampered)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** Since M7 the token check also asks the database whether the account still exists. */
    @Test
    void aValidTokenOfADeletedAccountIsRefused() {
        String token = accessTokenOfNewUser("anna@example.com");
        jdbc.update("DELETE FROM accounts WHERE email = ?", "anna@example.com"); // the profile goes with it

        assertThat(getWithToken(USERS_ME, token))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    private Long idOfNewVerifiedUser(String email) {
        registerUser(email);
        verifyEmail(email);
        return accounts.findByEmail(email).orElseThrow().getId();
    }

    private static String sign(JwtEncoder encoder, Long accountId, String role, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(accountId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim(JwtService.ROLE_CLAIM, role)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
