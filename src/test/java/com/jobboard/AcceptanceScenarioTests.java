package com.jobboard;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The MVP acceptance scenario from the plan, as one story told through the HTTP API, step by step.
 * The other test classes check each feature in detail; this one checks that they work together.
 * Steps share state (the same company, jobs and people), so it's one test, split into methods.
 */
class AcceptanceScenarioTests extends ApiTestBase {

    private static final Pattern RESET_LINK =
            Pattern.compile("http://localhost:5173/reset-password\\?token=([A-Za-z0-9_-]+)");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @Autowired
    private JdbcTemplate jdbc;

    private String acme;
    private Number acmeId;
    private Long javaJob;
    private Long secondJob;
    private Long thirdJob;
    private String anna;
    private String annaPublicId;
    private String eva;
    private String evaPublicId;

    @Test
    void theWholeStory() {
        aCompanyJoinsAndPublishesAJob();                    // 1
        anonymousVisitorsFindOnlyPublicJobs();              // 2
        aJobSeekerAppliesWithTheirCv();                     // 3
        theCompanyReviewsAndDecides();                      // 4
        theJobSeekerWithdrawsAndAppliesAgain();             // 5
        aDeletedJobShowsAsRemoved();                        // 6
        theCompanyFindsAndInvitesTalent();                  // 7
        passwordsCanBeResetAndChanged();                    // 8
        everyoneStaysInTheirLane();                         // 9
        onlyEuCountriesAndEuros();                          // 11 (before 10: it needs the accounts)
        accountsCanBeDeleted();                             // 10
    }

    /** 1. Register, verify, log in; publishing needs a complete profile; at most 60 days ahead. */
    private void aCompanyJoinsAndPublishesAJob() {
        registerCompany("hr@acme.eu");
        verifyEmail("hr@acme.eu");
        acme = accessTokenFor("hr@acme.eu");
        acmeId = jsonValue(getWithToken("/api/v1/companies/me", acme).exchange(), "$.id");

        javaJob = createJob(acme, jobFields());
        assertThat(post("/api/v1/jobs/" + javaJob + "/publish", acme))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Add your company's country and description to its profile before publishing a job.");

        completeCompanyProfile(acme);
        assertThat(uploadWithToken("/api/v1/companies/me/logo", acme,
                new MockMultipartFile("file", "acme.png", "image/png", PNG))).hasStatus(HttpStatus.OK);
        assertThat(post("/api/v1/jobs/" + javaJob + "/publish", acme)).hasStatus(HttpStatus.OK);

        Map<String, Object> tooLate = jobFields();
        tooLate.put("expirationDate", today().plusDays(61).toString());
        assertThat(postJsonWithToken("/api/v1/jobs", acme, toJson(tooLate))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    /** 2. Every filter finds the job; drafts, closed, expired and deleted jobs never appear. */
    private void anonymousVisitorsFindOnlyPublicJobs() {
        createJob(acme, jobFields());                                         // a draft
        Long closed = publishedJob(acme, jobFields());
        assertThat(post("/api/v1/jobs/" + closed + "/close", acme)).hasStatus(HttpStatus.OK);
        Long expired = publishedJob(acme, jobFields());
        // The API only accepts future dates, so the database plays "time passes".
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().minusDays(1), expired);
        Long deleted = publishedJob(acme, jobFields());
        assertThat(deleteWithToken("/api/v1/jobs/" + deleted, acme)).hasStatus(HttpStatus.NO_CONTENT);

        List<String[]> filters = List.of(
                new String[]{},
                new String[]{"q", "java"},
                new String[]{"country", "de"},
                new String[]{"city", "Berlin"},
                new String[]{"workMode", "HYBRID"},
                new String[]{"employmentType", "FULL_TIME"},
                new String[]{"experienceLevel", "MID"},
                new String[]{"categoryId", categoryId("Software Development").toString()},
                new String[]{"skills", "spring boot"},
                new String[]{"minSalary", "50000", "salaryPeriod", "YEAR"},   // 4,500 a month = 54,000 a year
                new String[]{"companyId", acmeId.toString()});
        for (String[] filter : filters) {
            assertThat(jobsFound(filter)).as(String.join("=", filter)).containsExactly(javaJob.intValue());
        }
    }

    /** 3. No CV, no application; a complete profile, a saved job, one application only. */
    private void aJobSeekerAppliesWithTheirCv() {
        anna = accessTokenOfNewUser("anna@example.com");
        assertThat(apply(javaJob, anna))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("Upload your CV before applying.");

        profile(anna, "Anna", "Novak", "+386 40 123 456", "SI", true, "Java", "Spring Boot");
        uploadCv(anna, "anna-novak-cv.pdf");
        assertThat(putJsonWithToken("/api/v1/users/me/saved-jobs/" + javaJob, anna, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(apply(javaJob, anna)).hasStatus(HttpStatus.CREATED);
        assertThat(apply(javaJob, anna)).hasStatus(HttpStatus.CONFLICT);
    }

    /** 4. Opening marks REVIEWED; ACCEPTED, then REJECTED; the applicant sees each change. */
    private void theCompanyReviewsAndDecides() {
        Number applicationId = jsonValue(getWithToken("/api/v1/jobs/" + javaJob + "/applications", acme).exchange(),
                "$[0].id");

        assertThat(getWithToken("/api/v1/applications/" + applicationId, acme))
                .bodyJson().extractingPath("$.applicant.lastName").isEqualTo("Novak");
        assertThat(myApplicationStatus(javaJob)).isEqualTo("REVIEWED");

        for (String status : List.of("ACCEPTED", "REJECTED")) {
            assertThat(mvc.patch().uri("/api/v1/applications/" + applicationId + "/status")
                    .header("Authorization", "Bearer " + acme)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + status + "\"}"))
                    .hasStatus(HttpStatus.OK);
            assertThat(myApplicationStatus(javaJob)).isEqualTo(status);
        }
    }

    /** 5. Withdraw, then apply again: the same application comes back. */
    private void theJobSeekerWithdrawsAndAppliesAgain() {
        secondJob = publishedJob(acme, jobFields());
        Number id = jsonValue(apply(secondJob, anna), "$.id");

        assertThat(post("/api/v1/applications/" + id + "/withdraw", anna))
                .bodyJson().extractingPath("$.status").isEqualTo("WITHDRAWN");
        MvcTestResult again = apply(secondJob, anna);
        assertThat(again).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.status").isEqualTo("APPLIED");
        assertThat((Number) jsonValue(again, "$.id")).isEqualTo(id);
    }

    /** 6. The company deletes a job; its applicant still sees the application, with "Job removed". */
    private void aDeletedJobShowsAsRemoved() {
        assertThat(deleteWithToken("/api/v1/jobs/" + secondJob, acme)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken("/api/v1/users/me/applications", anna)).bodyJson()
                .extractingPath("$[?(@.job.removed == true)].job.company.name").isEqualTo(List.of("Acme"));
    }

    /** 7. Anonymous talent search, an invitation by email, no re-invites, an anonymous decline, 20 a day. */
    private void theCompanyFindsAndInvitesTalent() {
        String marko = accessTokenOfNewUser("marko@example.com");
        profile(marko, "Marko", "Horvat", null, "HR", false, "Java");                // private
        eva = accessTokenOfNewUser("eva@example.com");
        profile(eva, "Eva", "Kovač", null, "SI", true, "Python");
        uploadCv(eva, "eva-cv.pdf");

        MvcTestResult found = getWithToken("/api/v1/talent?skills=java", acme).exchange();
        assertThat(found).bodyJson().extractingPath("$.totalElements").isEqualTo(1); // not Marko: private
        annaPublicId = jsonValue(found, "$.content[0].publicId");
        assertThat(body(found)).doesNotContain("Anna", "Novak", "anna@example.com", "+386", "anna-novak-cv");
        evaPublicId = jsonValue(getWithToken("/api/v1/talent?skills=python", acme).exchange(), "$.content[0].publicId");

        thirdJob = publishedJob(acme, jobFields());
        assertThat(invite(annaPublicId, thirdJob)).hasStatus(HttpStatus.CREATED);
        assertThat(mail.sentTo("anna@example.com").getLast().getSubject()).isEqualTo("Acme invites you to apply");
        assertThat(getWithToken("/api/v1/users/me/invitations", anna)).bodyJson()
                .extractingPath("$[0].job.id").isEqualTo(thirdJob.intValue());
        assertThat(invite(annaPublicId, thirdJob)).hasStatus(HttpStatus.CONFLICT);

        assertThat(invite(evaPublicId, thirdJob)).hasStatus(HttpStatus.CREATED);
        Number evaInvitation = jsonValue(getWithToken("/api/v1/users/me/invitations", eva).exchange(), "$[0].id");
        assertThat(post("/api/v1/users/me/invitations/" + evaInvitation + "/decline", eva)).hasStatus(HttpStatus.OK);
        MvcTestResult sent = getWithToken("/api/v1/companies/me/invitations", acme).exchange();
        assertThat(sent).bodyJson().extractingPath("$[?(@.candidatePublicId == '" + evaPublicId + "')].status")
                .isEqualTo(List.of("DECLINED"));
        assertThat(body(sent)).doesNotContain("Eva", "Kovač", "eva@example.com");

        // 2 sent so far; 18 more make 20 for today, and the 21st is refused.
        for (int i = 0; i < 9; i++) {
            Long job = publishedJob(acme, jobFields());
            assertThat(invite(annaPublicId, job)).hasStatus(HttpStatus.CREATED);
            assertThat(invite(evaPublicId, job)).hasStatus(HttpStatus.CREATED);
        }
        assertThat(invite(annaPublicId, javaJob)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    /** 8. Forgot + reset, change; an unverified account can't log in but can get a new link. */
    private void passwordsCanBeResetAndChanged() {
        assertThat(postJson("/api/v1/auth/forgot-password", "{\"email\": \"anna@example.com\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(postJson("/api/v1/auth/reset-password", """
                {"token": "%s", "newPassword": "reset-secret-1"}
                """.formatted(tokenFromNewestEmail("anna@example.com", RESET_LINK)))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(login("anna@example.com", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        anna = jsonValue(login("anna@example.com", "reset-secret-1").exchange(), "$.accessToken");

        assertThat(putJsonWithToken("/api/v1/account/password", anna, """
                {"currentPassword": "reset-secret-1", "newPassword": "changed-secret-2"}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(login("anna@example.com", "changed-secret-2")).hasStatus(HttpStatus.OK);

        registerUser("late@example.com");
        assertThat(login("late@example.com", PASSWORD)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(postJson("/api/v1/auth/resend-verification", "{\"email\": \"late@example.com\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mail.sentTo("late@example.com")).hasSize(2);
    }

    /** 9. Roles and ownership. */
    private void everyoneStaysInTheirLane() {
        assertThat(postJsonWithToken("/api/v1/jobs", anna, toJson(jobFields()))).hasStatus(HttpStatus.FORBIDDEN);
        String globex = accessTokenOfNewCompany("jobs@globex.eu");
        assertThat(putJsonWithToken("/api/v1/jobs/" + javaJob, globex, toJson(jobFields())))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/users/me")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    /** 11. The EU and the euro only. */
    private void onlyEuCountriesAndEuros() {
        assertThat(putJsonWithToken("/api/v1/users/me", anna, """
                {"firstName": "Anna", "lastName": "Novak", "country": "US", "profilePublic": true}
                """)).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[0].field").isEqualTo("country");

        Map<String, Object> dollars = jobFields();
        dollars.put("salary", Map.of("min", 3000, "max", 4500, "currency", "USD", "period", "MONTH"));
        assertThat(postJsonWithToken("/api/v1/jobs", acme, toJson(dollars))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    /** 10. A user disappears with their files; a company is hidden, its email freed, its history kept. */
    private void accountsCanBeDeleted() {
        int filesBefore = uploadedFiles().size();
        assertThat(deleteAccount(eva)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(uploadedFiles()).hasSize(filesBefore - 1);                        // Eva's CV
        assertThat(login("eva@example.com", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(body(getWithToken("/api/v1/companies/me/invitations", acme).exchange())).doesNotContain(evaPublicId);

        assertThat(deleteAccount(acme)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/companies/" + acmeId)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/jobs")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
        assertThat(uploadedFiles()).hasSize(filesBefore - 2);                        // and Acme's logo
        assertThat(getWithToken("/api/v1/users/me/applications", anna)).bodyJson()
                .extractingPath("$[*].job.company.name").isEqualTo(List.of("Acme", "Acme"));
        assertThat(getWithToken("/api/v1/users/me/applications", anna)).bodyJson()
                .extractingPath("$[*].job.removed").isEqualTo(List.of(true, true));
        registerCompany("hr@acme.eu");                                                // the address is free again
    }

    // ---- Small helpers -----------------------------------------------------------------------------

    private MvcTestResult post(String uri, String token) {
        return postJsonWithToken(uri, token, "").exchange();
    }

    private MvcTestResult apply(Long jobId, String token) {
        return postJsonWithToken("/api/v1/jobs/" + jobId + "/applications", token, "{}").exchange();
    }

    private MvcTestResult invite(String publicId, Long jobId) {
        return postJsonWithToken("/api/v1/talent/" + publicId + "/invitations", acme,
                "{\"jobId\": " + jobId + ", \"message\": \"We'd love to hear from you.\"}").exchange();
    }

    private MvcTestResult deleteAccount(String token) {
        return deleteWithToken("/api/v1/account", token).contentType(MediaType.APPLICATION_JSON)
                .content(toJson(Map.of("password", PASSWORD))).exchange();
    }

    private List<Integer> jobsFound(String... params) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.get().uri("/api/v1/jobs");
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return jsonValue(request.exchange(), "$.content[*].id");
    }

    private String myApplicationStatus(Long jobId) {
        List<String> statuses = jsonValue(getWithToken("/api/v1/users/me/applications", anna).exchange(),
                "$[?(@.job.id == " + jobId + ")].status");
        return statuses.getFirst();
    }

    private void profile(String token, String firstName, String lastName, String phone, String country,
                         boolean isPublic, String... skills) {
        assertThat(putJsonWithToken("/api/v1/users/me", token, """
                {"firstName": "%s", "lastName": "%s", "headline": "Developer", %s"city": "Ljubljana",
                 "country": "%s", "profilePublic": %s}
                """.formatted(firstName, lastName, phone == null ? "" : "\"phone\": \"" + phone + "\", ", country,
                isPublic))).hasStatus(HttpStatus.OK);
        assertThat(putJsonWithToken("/api/v1/users/me/skills", token, toJson(Map.of("skills", List.of(skills)))))
                .hasStatus(HttpStatus.OK);
    }

    private static String body(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
