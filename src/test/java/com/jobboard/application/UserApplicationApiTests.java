package com.jobboard.application;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** A job seeker applying, listing, withdrawing and re-applying. */
class UserApplicationApiTests extends ApiTestBase {

    private static final String MY_APPLICATIONS = "/api/v1/users/me/applications";

    private String company;
    private Long jobId;
    private String anna;

    @BeforeEach
    void aPublishedJobAndAUserWithACv() {
        company = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(company);
        jobId = publishedJob(company, jobFields());
        anna = accessTokenOfNewUser("anna@example.com");
        uploadCv(anna, "anna-cv.pdf");
    }

    @Test
    void appliesWithACoverLetter() {
        assertThat(apply(anna, jobId, """
                {"coverLetter": "  I'd love to join.  "}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"status": "APPLIED", "coverLetter": "I'd love to join.",
                         "job": {"id": %d, "title": "Java Developer", "company": {"name": "Acme"}, "removed": false},
                         "cv": {"filename": "anna-cv.pdf"}}
                        """.formatted(jobId));
    }

    @Test
    void theBodyIsOptional() {
        assertThat(mvc.post().uri("/api/v1/jobs/" + jobId + "/applications").header("Authorization", "Bearer " + anna))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.coverLetter").isNull();
    }

    @Test
    void applyingNeedsACv() {
        String marko = accessTokenOfNewUser("marko@example.com");

        assertThat(apply(marko, jobId, "{}"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("Upload your CV before applying.");
    }

    @Test
    void applyingTwiceIs409() {
        apply(anna, jobId, "{}");

        assertThat(apply(anna, jobId, "{}"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("You've already applied to this job.");
    }

    @Test
    void onlyPublicJobsTakeApplications() {
        Long draft = createJob(company, jobFields());
        Long closed = publishedJob(company, jobFields());
        postJsonWithToken("/api/v1/jobs/" + closed + "/close", company, "").exchange();

        assertThat(apply(anna, draft, "{}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(apply(anna, closed, "{}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(apply(anna, 999_999L, "{}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void companiesCantApply() {
        assertThat(apply(company, jobId, "{}")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void withdrawsAndAppliesAgain() {
        Number id = jsonValue(apply(anna, jobId, "{}"), "$.id");

        assertThat(withdraw(anna, id))
                .hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("WITHDRAWN");
        assertThat(withdraw(anna, id)).hasStatus(HttpStatus.CONFLICT);

        assertThat(apply(anna, jobId, """
                {"coverLetter": "Changed my mind."}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"id": %d, "status": "APPLIED", "coverLetter": "Changed my mind."}
                        """.formatted(id.longValue()));
    }

    @Test
    void nobodyElseCanWithdrawIt() {
        Number id = jsonValue(apply(anna, jobId, "{}"), "$.id");
        String marko = accessTokenOfNewUser("marko@example.com");

        assertThat(withdraw(marko, id)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsMyApplicationsNewestFirstAndShowsRemovedJobs() {
        Long secondJob = publishedJob(company, jobFields());
        apply(anna, jobId, "{}");
        apply(anna, secondJob, "{}");
        deleteWithToken("/api/v1/jobs/" + secondJob, company).exchange();

        assertThat(getWithToken(MY_APPLICATIONS, anna))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"job": {"id": null, "title": null, "company": {"name": "Acme"}, "removed": true}},
                         {"job": {"id": %d, "title": "Java Developer", "removed": false}}]
                        """.formatted(jobId));
    }

    @Test
    void aNewCvDoesntChangeAnApplicationAndTheOldFileIsKept() {
        apply(anna, jobId, "{}");

        uploadCv(anna, "new-cv.pdf");

        assertThat(getWithToken(MY_APPLICATIONS, anna)).bodyJson().extractingPath("$[0].cv.filename")
                .isEqualTo("anna-cv.pdf");
        assertThat(uploadedFiles()).hasSize(2);
    }

    @Test
    void deletingTheCvKeepsTheFileAnApplicationUses() {
        apply(anna, jobId, "{}");

        assertThat(deleteWithToken("/api/v1/users/me/cv", anna)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(uploadedFiles()).hasSize(1);
        assertThat(getWithToken("/api/v1/users/me", anna)).bodyJson().extractingPath("$.cv").isNull();
    }

    @Test
    void reapplyingWithANewCvDeletesTheOldUnusedFile() {
        Number id = jsonValue(apply(anna, jobId, "{}"), "$.id");
        Path firstCv = uploadedFiles().getFirst();
        uploadCv(anna, "new-cv.pdf"); // the first file stays: the application uses it
        withdraw(anna, id);

        apply(anna, jobId, "{}");

        assertThat(firstCv).doesNotExist();
        assertThat(uploadedFiles()).hasSize(1);
        assertThat(getWithToken(MY_APPLICATIONS, anna)).bodyJson().extractingPath("$[0].cv.filename")
                .isEqualTo("new-cv.pdf");
    }

    private MvcTestResult apply(String token, Long job, String json) {
        return postJsonWithToken("/api/v1/jobs/" + job + "/applications", token, json).exchange();
    }

    private MvcTestResult withdraw(String token, Number applicationId) {
        return postJsonWithToken("/api/v1/applications/" + applicationId + "/withdraw", token, "").exchange();
    }
}
