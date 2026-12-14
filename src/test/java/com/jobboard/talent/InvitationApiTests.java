package com.jobboard.talent;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class InvitationApiTests extends ApiTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    private String company;
    private Long jobId;
    private String anna;
    private String annaId;

    @BeforeEach
    void aCompanyWithAJobAndAPublicCandidate() {
        company = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(company);
        jobId = publishedJob(company, jobFields());
        anna = accessTokenOfNewUser("anna@example.com");
        makePublic(anna, "Anna", "Novak");
        annaId = publicIdOf("anna@example.com");
    }

    @Test
    void invitesACandidateWhoGetsAnEmailAndSeesTheInvitation() {
        assertThat(invite(annaId, jobId, "We'd love to meet you."))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"jobId": %d, "jobTitle": "Java Developer", "candidatePublicId": "%s", "status": "PENDING",
                         "message": "We'd love to meet you.", "applicationId": null}
                        """.formatted(jobId, annaId));

        SimpleMailMessage email = mail.sentTo("anna@example.com").getLast();
        assertThat(email.getSubject()).isEqualTo("Acme invites you to apply");
        assertThat(email.getText()).contains("Java Developer", "http://localhost:5173/jobs/" + jobId,
                "We'd love to meet you.");

        assertThat(getWithToken("/api/v1/users/me/invitations", anna))
                .bodyJson().isLenientlyEqualTo("""
                        [{"job": {"id": %d, "title": "Java Developer", "company": {"name": "Acme"}},
                          "message": "We'd love to meet you.", "status": "PENDING"}]
                        """.formatted(jobId));
    }

    @Test
    void aCandidateIsInvitedToAJobOnlyOnce() {
        invite(annaId, jobId, null);

        assertThat(invite(annaId, jobId, null))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("This candidate has already been invited to this job.");
        assertThat(invite(annaId, publishedJob(company, jobFields()), null)).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void onlyOwnPublicJobsAndPublicProfiles() {
        Long draft = createJob(company, jobFields());
        String other = accessTokenOfNewCompany("jobs@other.eu");
        completeCompanyProfile(other);
        Long otherJob = publishedJob(other, jobFields());
        registerUser("marko@example.com"); // profiles are private until made public

        assertThat(invite(annaId, draft, null)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(invite(annaId, otherJob, null)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(invite(publicIdOf("marko@example.com"), jobId, null)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aDeclinedInvitationStaysAnonymousAndCantBeSentAgain() {
        Number id = jsonValue(invite(annaId, jobId, null), "$.id");

        assertThat(decline(anna, id)).hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("DECLINED");
        assertThat(decline(anna, id)).hasStatus(HttpStatus.CONFLICT);

        MvcTestResult sent = getWithToken("/api/v1/companies/me/invitations", company).exchange();
        assertThat(sent).bodyJson().isLenientlyEqualTo("""
                [{"candidatePublicId": "%s", "status": "DECLINED", "applicationId": null}]
                """.formatted(annaId));
        assertThat(new String(sent.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .doesNotContain("Anna", "Novak", "anna@example.com");
        assertThat(invite(annaId, jobId, null)).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void applyingAnswersTheInvitationAndRevealsTheCandidate() {
        invite(annaId, jobId, null);
        uploadCv(anna, "cv.pdf");
        Number applicationId = jsonValue(postJsonWithToken("/api/v1/jobs/" + jobId + "/applications", anna, "{}")
                .exchange(), "$.id");

        assertThat(getWithToken("/api/v1/users/me/invitations", anna))
                .bodyJson().extractingPath("$[0].status").isEqualTo("APPLIED");
        assertThat(getWithToken("/api/v1/companies/me/invitations", company))
                .bodyJson().extractingPath("$[0].applicationId").isEqualTo(applicationId.intValue());
        assertThat(getWithToken("/api/v1/applications/" + applicationId, company))
                .bodyJson().extractingPath("$.applicant.lastName").isEqualTo("Novak");
    }

    @Test
    void theTwentyFirstInvitationOfTheDayIsRefused() {
        for (int i = 0; i < InvitationService.DAILY_LIMIT; i++) {
            assertThat(invite(annaId, publishedJob(company, jobFields()), null)).hasStatus(HttpStatus.CREATED);
        }

        assertThat(invite(annaId, jobId, null))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("You can send at most 20 invitations a day. Try again tomorrow.");

        // A new day: yesterday's invitations don't count any more.
        jdbc.update("UPDATE talent_invitations SET created_at = created_at - INTERVAL 2 DAY");
        assertThat(invite(annaId, jobId, null)).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void eachSideUsesOnlyItsOwnEndpoints() {
        assertThat(postJsonWithToken("/api/v1/talent/" + annaId + "/invitations", anna, """
                {"jobId": %d}
                """.formatted(jobId))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(getWithToken("/api/v1/users/me/invitations", company)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(getWithToken("/api/v1/companies/me/invitations", anna)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void nobodyElseCanDeclineIt() {
        Number id = jsonValue(invite(annaId, jobId, null), "$.id");
        String eva = accessTokenOfNewUser("eva@example.com");

        assertThat(decline(eva, id)).hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult invite(String publicId, Long job, String message) {
        String body = message == null ? "{\"jobId\": %d}".formatted(job)
                : "{\"jobId\": %d, \"message\": \"%s\"}".formatted(job, message);
        return postJsonWithToken("/api/v1/talent/" + publicId + "/invitations", company, body).exchange();
    }

    private MvcTestResult decline(String token, Number invitationId) {
        return postJsonWithToken("/api/v1/users/me/invitations/" + invitationId + "/decline", token, "").exchange();
    }

    private void makePublic(String token, String firstName, String lastName) {
        assertThat(putJsonWithToken("/api/v1/users/me", token, """
                {"firstName": "%s", "lastName": "%s", "headline": "Backend developer", "profilePublic": true}
                """.formatted(firstName, lastName))).hasStatus(HttpStatus.OK);
    }

    private String publicIdOf(String email) {
        return jdbc.queryForObject(
                "SELECT u.public_id FROM users u JOIN accounts a ON a.id = u.account_id WHERE a.email = ?",
                String.class, email);
    }
}
