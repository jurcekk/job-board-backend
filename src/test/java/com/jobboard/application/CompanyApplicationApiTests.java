package com.jobboard.application;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** A company reviewing the applications to its job. */
class CompanyApplicationApiTests extends ApiTestBase {

    private String company;
    private Long jobId;
    private String anna;
    private Number applicationId;

    @BeforeEach
    void annaAppliedToAcmesJob() {
        company = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(company);
        jobId = publishedJob(company, jobFields());
        anna = accessTokenOfNewUser("anna@example.com");
        assertThat(putJsonWithToken("/api/v1/users/me", anna, """
                {"firstName": "Anna", "lastName": "Novak", "headline": "Backend developer", "phone": "+386 40 123 456",
                 "city": "Ljubljana", "country": "SI", "profilePublic": false}
                """)).hasStatus(HttpStatus.OK);
        uploadCv(anna, "anna-cv.pdf");
        applicationId = jsonValue(postJsonWithToken("/api/v1/jobs/" + jobId + "/applications", anna, """
                {"coverLetter": "Hello Acme!"}
                """).exchange(), "$.id");
    }

    @Test
    void listsTheApplicationsToItsJob() {
        assertThat(getWithToken("/api/v1/jobs/" + jobId + "/applications", company))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"id": %d, "firstName": "Anna", "lastName": "Novak", "headline": "Backend developer",
                          "status": "APPLIED"}]
                        """.formatted(applicationId.longValue()));
    }

    @Test
    void openingAnApplicationShowsTheApplicantAndMarksItReviewed() {
        assertThat(open(company))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"jobId": %d, "jobTitle": "Java Developer", "coverLetter": "Hello Acme!", "status": "REVIEWED",
                         "applicant": {"firstName": "Anna", "lastName": "Novak", "email": "anna@example.com",
                                       "phone": "+386 40 123 456", "city": "Ljubljana", "country": "SI"},
                         "cv": {"filename": "anna-cv.pdf"}, "cvUrl": "/api/v1/applications/%d/cv"}
                        """.formatted(jobId, applicationId.longValue()));

        // The applicant sees it too.
        assertThat(getWithToken("/api/v1/users/me/applications", anna))
                .bodyJson().extractingPath("$[0].status").isEqualTo("REVIEWED");
    }

    @Test
    void acceptsThenSwitchesToRejected() {
        assertThat(decide(company, "ACCEPTED"))
                .hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("ACCEPTED");
        assertThat(getWithToken("/api/v1/users/me/applications", anna))
                .bodyJson().extractingPath("$[0].status").isEqualTo("ACCEPTED");

        assertThat(decide(company, "REJECTED"))
                .hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("REJECTED");
        assertThat(getWithToken("/api/v1/users/me/applications", anna))
                .bodyJson().extractingPath("$[0].status").isEqualTo("REJECTED");
    }

    @Test
    void theCompanyCanOnlyAcceptOrReject() {
        assertThat(decide(company, "WITHDRAWN")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(decide(company, "MAYBE")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aWithdrawnApplicationDisappearsForTheCompany() {
        postJsonWithToken("/api/v1/applications/" + applicationId + "/withdraw", anna, "").exchange();

        assertThat(getWithToken("/api/v1/jobs/" + jobId + "/applications", company)).bodyJson().isEqualTo("[]");
        assertThat(open(company)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(decide(company, "ACCEPTED")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void otherCompaniesSeeNothing() {
        String other = accessTokenOfNewCompany("jobs@other.eu");

        assertThat(getWithToken("/api/v1/jobs/" + jobId + "/applications", other)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(open(other)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(decide(other, "REJECTED")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(getWithToken("/api/v1/applications/" + applicationId + "/cv", other)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void usersCantReviewApplications() {
        assertThat(open(anna)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(decide(anna, "ACCEPTED")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(getWithToken("/api/v1/jobs/" + jobId + "/applications", anna)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void theCvCanBeDownloadedByTheCompanyAndTheApplicantOnly() {
        uploadCv(anna, "newer-cv.pdf"); // the application keeps the CV it was sent with

        for (String token : new String[]{company, anna}) {
            MvcTestResult result = getWithToken("/api/v1/applications/" + applicationId + "/cv", token).exchange();
            assertThat(result).hasStatus(HttpStatus.OK).hasContentType(MediaType.APPLICATION_PDF);
            assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("anna-cv.pdf");
            assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(SAMPLE_PDF);
        }
        String marko = accessTokenOfNewUser("marko@example.com");
        assertThat(getWithToken("/api/v1/applications/" + applicationId + "/cv", marko)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aDeletedJobsApplicationsAreGoneForTheCompanyButStayForTheApplicant() {
        deleteWithToken("/api/v1/jobs/" + jobId, company).exchange();

        assertThat(getWithToken("/api/v1/jobs/" + jobId + "/applications", company)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(open(company)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(getWithToken("/api/v1/users/me/applications", anna))
                .bodyJson().extractingPath("$[0].job.removed").isEqualTo(true);
    }

    private MvcTestResult open(String token) {
        return getWithToken("/api/v1/applications/" + applicationId, token).exchange();
    }

    private MvcTestResult decide(String token, String status) {
        return mvc.patch().uri("/api/v1/applications/" + applicationId + "/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status": "%s"}
                        """.formatted(status))
                .exchange();
    }
}
