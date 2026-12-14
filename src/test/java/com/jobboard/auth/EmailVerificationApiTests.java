package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EmailVerificationApiTests extends ApiTestBase {

    private static final String VERIFY_URL = "/api/v1/auth/verify-email";
    private static final String RESEND_URL = "/api/v1/auth/resend-verification";
    private static final Pattern LINK = Pattern.compile("http://localhost:5173/verify-email\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AccountTokenRepository tokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registeringSendsAVerificationLink() {
        registerUser("Anna@Example.com");

        assertThat(mail.sentTo("anna@example.com")).singleElement().satisfies(email -> {
            assertThat(email.getFrom()).isEqualTo("Job Board <no-reply@jobboard.local>");
            assertThat(email.getSubject()).isEqualTo("Confirm your email address");
            assertThat(email.getText()).containsPattern(LINK).contains("within 24 hours");
        });

        // The database holds only the hash of the token from the email, valid for 24 hours.
        String token = tokenFromLastEmailTo("anna@example.com");
        assertThat(tokens.findAll()).singleElement().satisfies(stored -> {
            assertThat(stored.getType()).isEqualTo(TokenType.EMAIL_VERIFICATION);
            assertThat(stored.getTokenHash()).isNotEqualTo(token).isEqualTo(AccountTokenService.hash(token));
            assertThat(stored.getExpiresAt())
                    .isCloseTo(Instant.now().plus(Duration.ofHours(24)), within(1, ChronoUnit.MINUTES));
        });
    }

    @Test
    void theLinkFromTheEmailVerifiesTheAccount() {
        registerUser("anna@example.com");

        assertThat(verify(tokenFromLastEmailTo("anna@example.com"))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(isVerified("anna@example.com")).isTrue();
    }

    @Test
    void aLinkWorksOnlyOnce() {
        registerUser("anna@example.com");
        String token = tokenFromLastEmailTo("anna@example.com");
        assertThat(verify(token)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(verify(token))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo(AccountTokenService.INVALID_LINK);
    }

    @Test
    void rejectsAnExpiredLink() {
        registerUser("anna@example.com");
        String token = tokenFromLastEmailTo("anna@example.com");
        // Travel in time: make the link look as if it was sent 25 hours ago.
        jdbc.update("UPDATE account_tokens SET expires_at = expires_at - INTERVAL 25 HOUR");

        assertThat(verify(token)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(isVerified("anna@example.com")).isFalse();
    }

    @Test
    void rejectsAMadeUpToken() {
        assertThat(verify("made-up-token"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo(AccountTokenService.INVALID_LINK);
    }

    @Test
    void resendingSendsANewLinkAndTheOldOneStopsWorking() {
        registerUser("anna@example.com");
        String oldToken = tokenFromLastEmailTo("anna@example.com");

        assertThat(resend("ANNA@example.com")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mail.sentTo("anna@example.com")).hasSize(2);
        String newToken = tokenFromLastEmailTo("anna@example.com");
        assertThat(verify(oldToken)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(verify(newToken)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void resendGivesTheSameAnswerForUnknownAndVerifiedEmails() {
        registerUser("anna@example.com");
        assertThat(verify(tokenFromLastEmailTo("anna@example.com"))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(resend("anna@example.com")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(resend("nobody@example.com")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mail.sentTo("anna@example.com")).hasSize(1); // only the one from registering
        assertThat(mail.sentTo("nobody@example.com")).isEmpty();
    }

    @Test
    void theAccountIsKeptWhenTheEmailCannotBeSent() {
        mail.goDown();
        registerUser("anna@example.com"); // still 201 Created
        assertThat(mail.sentTo("anna@example.com")).isEmpty();

        mail.comeBackUp();
        assertThat(resend("anna@example.com")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(verify(tokenFromLastEmailTo("anna@example.com"))).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void rejectsInvalidFields() {
        assertThat(postJson(VERIFY_URL, "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("token");

        assertThat(postJson(RESEND_URL, """
                {"email": "not-an-email"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("email");
    }

    private void registerUser(String email) {
        assertThat(postJson("/api/v1/auth/register/user", """
                {"email": "%s", "password": "correct-horse", "firstName": "Anna", "lastName": "Novak"}
                """.formatted(email)))
                .hasStatus(HttpStatus.CREATED);
    }

    private MockMvcTester.MockMvcRequestBuilder verify(String token) {
        return postJson(VERIFY_URL, """
                {"token": "%s"}
                """.formatted(token));
    }

    private MockMvcTester.MockMvcRequestBuilder resend(String email) {
        return postJson(RESEND_URL, """
                {"email": "%s"}
                """.formatted(email));
    }

    /** Reads the token from the link in the newest email, like a person clicking it would. */
    private String tokenFromLastEmailTo(String email) {
        List<SimpleMailMessage> emails = mail.sentTo(email);
        assertThat(emails).as("emails sent to " + email).isNotEmpty();
        Matcher link = LINK.matcher(emails.getLast().getText());
        assertThat(link.find()).as("the email contains a verification link").isTrue();
        return link.group(1);
    }

    private boolean isVerified(String email) {
        return accounts.findByEmail(email).orElseThrow().isEmailVerified();
    }
}
