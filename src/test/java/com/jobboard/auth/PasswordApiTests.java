package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PasswordApiTests extends ApiTestBase {

    private static final String CHANGE_URL = "/api/v1/account/password";
    private static final String FORGOT_URL = "/api/v1/auth/forgot-password";
    private static final String RESET_URL = "/api/v1/auth/reset-password";
    private static final Pattern RESET_LINK =
            Pattern.compile("http://localhost:5173/reset-password\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    private AccountTokenRepository tokens;

    @Autowired
    private JdbcTemplate jdbc;

    // ---- Change password (logged in) ---------------------------------------------------------------

    @Test
    void aLoggedInAccountCanChangeItsPassword() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(changePassword(token, PASSWORD, "brand-new-secret")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(login("anna@example.com", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("anna@example.com", "brand-new-secret")).hasStatus(HttpStatus.OK);
    }

    @Test
    void changingThePasswordNeedsTheCurrentOne() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(changePassword(token, "not-my-password", "brand-new-secret"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("The current password is wrong.");
        assertThat(login("hr@acme.eu", PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    void theNewPasswordMustFollowThePasswordRules() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(changePassword(token, PASSWORD, "short"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("newPassword");
    }

    @Test
    void changingThePasswordNeedsALogin() {
        assertThat(mvc.put().uri(CHANGE_URL).contentType(MediaType.APPLICATION_JSON).content("""
                {"currentPassword": "correct-horse", "newPassword": "brand-new-secret"}
                """))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // ---- Forgot and reset password (by email) ------------------------------------------------------

    @Test
    void forgotPasswordEmailsALinkThatWorksForOneHour() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");

        assertThat(forgotPassword("Anna@Example.com")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mail.sentTo("anna@example.com").getLast()).satisfies(email -> {
            assertThat(email.getSubject()).isEqualTo("Reset your password");
            assertThat(email.getText()).containsPattern(RESET_LINK).contains("within 1 hour");
        });
        String token = tokenFromNewestEmail("anna@example.com", RESET_LINK);
        assertThat(tokens.findAll())
                .filteredOn(stored -> stored.getType() == TokenType.PASSWORD_RESET)
                .singleElement()
                .satisfies(stored -> {
                    assertThat(stored.getTokenHash()).isEqualTo(AccountTokenService.hash(token));
                    assertThat(stored.getExpiresAt())
                            .isCloseTo(Instant.now().plus(Duration.ofHours(1)), within(1, ChronoUnit.MINUTES));
                });
    }

    @Test
    void forgotPasswordGivesTheSameAnswerForAnUnknownEmail() {
        assertThat(forgotPassword("nobody@example.com")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mail.sentTo("nobody@example.com")).isEmpty();
    }

    @Test
    void theResetLinkSetsANewPassword() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");
        forgotPassword("anna@example.com").exchange();

        assertThat(resetPassword(tokenFromNewestEmail("anna@example.com", RESET_LINK), "brand-new-secret"))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(login("anna@example.com", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("anna@example.com", "brand-new-secret")).hasStatus(HttpStatus.OK);
    }

    @Test
    void aResetLinkWorksOnlyOnce() {
        registerUser("anna@example.com");
        forgotPassword("anna@example.com").exchange();
        String token = tokenFromNewestEmail("anna@example.com", RESET_LINK);
        assertThat(resetPassword(token, "brand-new-secret")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(resetPassword(token, "another-new-secret"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo(AccountTokenService.INVALID_LINK);
    }

    @Test
    void anExpiredResetLinkIsRefused() {
        registerUser("anna@example.com");
        forgotPassword("anna@example.com").exchange();
        String token = tokenFromNewestEmail("anna@example.com", RESET_LINK);
        jdbc.update("UPDATE account_tokens SET expires_at = expires_at - INTERVAL 61 MINUTE WHERE type = 'PASSWORD_RESET'");

        assertThat(resetPassword(token, "brand-new-secret")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(login("anna@example.com", "brand-new-secret")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aVerificationLinkCannotResetAPassword() {
        registerUser("anna@example.com");

        assertThat(resetPassword(verificationTokenSentTo("anna@example.com"), "brand-new-secret"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void resettingAlsoVerifiesTheEmail() {
        registerUser("anna@example.com"); // never clicks the verification link
        forgotPassword("anna@example.com").exchange();

        resetPassword(tokenFromNewestEmail("anna@example.com", RESET_LINK), "brand-new-secret").exchange();

        assertThat(login("anna@example.com", "brand-new-secret")).hasStatus(HttpStatus.OK);
    }

    @Test
    void theNewPasswordOfAResetMustFollowThePasswordRules() {
        assertThat(resetPassword("some-token", "short"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("newPassword");
    }

    private MockMvcTester.MockMvcRequestBuilder changePassword(String accessToken, String current, String next) {
        return putJsonWithToken(CHANGE_URL, accessToken, """
                {"currentPassword": "%s", "newPassword": "%s"}
                """.formatted(current, next));
    }

    private MockMvcTester.MockMvcRequestBuilder forgotPassword(String email) {
        return postJson(FORGOT_URL, """
                {"email": "%s"}
                """.formatted(email));
    }

    private MockMvcTester.MockMvcRequestBuilder resetPassword(String token, String newPassword) {
        return postJson(RESET_URL, """
                {"token": "%s", "newPassword": "%s"}
                """.formatted(token, newPassword));
    }
}
