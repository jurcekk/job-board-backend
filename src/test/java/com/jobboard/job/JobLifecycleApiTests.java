package com.jobboard.job;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** DRAFT → PUBLISHED → CLOSED → PUBLISHED again, and deleting. */
class JobLifecycleApiTests extends ApiTestBase {

    private static final String MY_JOBS = "/api/v1/companies/me/jobs";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void publishesADraft() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(token);
        Long id = createJob(token, jobFields());

        assertThat(publish(token, id))
                .hasStatus(HttpStatus.OK)
                .bodyJson().satisfies(json -> {
                    assertThat(json).extractingPath("$.status").isEqualTo("PUBLISHED");
                    assertThat(json).extractingPath("$.publishedAt").isNotNull();
                });
        assertThat(getWithToken(MY_JOBS, token)).bodyJson().extractingPath("$[0].status").isEqualTo("PUBLISHED");
    }

    @Test
    void publishingNeedsTheCompanysCountryAndDescription() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Long id = createJob(token, jobFields());

        assertThat(publish(token, id))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo(
                        "Add your company's country and description to its profile before publishing a job.");

        completeCompanyProfile(token);
        assertThat(publish(token, id)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aPublishedJobCantBePublishedAgain() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(token);
        Long id = publishedJob(token, jobFields());

        assertThat(publish(token, id))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("This job is already published.");
    }

    @Test
    void aClosedJobCanBeReopenedAndKeepsItsFirstPublicationDate() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(token);
        Long id = createJob(token, jobFields());
        String firstPublished = jsonValue(publish(token, id), "$.publishedAt");

        assertThat(close(token, id)).hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("CLOSED");

        assertThat(publish(token, id))
                .hasStatus(HttpStatus.OK)
                .bodyJson().satisfies(json -> {
                    assertThat(json).extractingPath("$.status").isEqualTo("PUBLISHED");
                    assertThat(json).extractingPath("$.publishedAt").isEqualTo(firstPublished);
                });
    }

    @Test
    void onlyAPublishedJobCanBeClosed() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Long id = createJob(token, jobFields());

        assertThat(close(token, id))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").isEqualTo("Only a published job can be closed.");
    }

    @Test
    void aDraftWithAnOutdatedExpirationDateCantBePublished() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(token);
        Long id = createJob(token, jobFields());
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().toString(), id);

        assertThat(publish(token, id))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").asString().startsWith("Change the expiration date first.");
    }

    @Test
    void aDeletedJobIsGoneButItsRowStays() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(token);
        Long id = publishedJob(token, jobFields());

        assertThat(deleteWithToken("/api/v1/jobs/" + id, token)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken(MY_JOBS, token)).bodyJson().isEqualTo("[]");
        assertThat(publish(token, id)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(putJsonWithToken("/api/v1/jobs/" + id, token, toJson(jobFields()))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(deleteWithToken("/api/v1/jobs/" + id, token)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM job_postings WHERE id = ?", Boolean.class, id))
                .isTrue();
    }

    @Test
    void anotherCompanysJobCantBePublishedClosedOrDeleted() {
        String acme = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(acme);
        Long id = publishedJob(acme, jobFields());
        String other = accessTokenOfNewCompany("jobs@other.eu");
        completeCompanyProfile(other);

        assertThat(publish(other, id)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(close(other, id)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(deleteWithToken("/api/v1/jobs/" + id, other)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(getWithToken(MY_JOBS, acme)).bodyJson().extractingPath("$[0].status").isEqualTo("PUBLISHED");
    }

    @Test
    void usersCantManageJobs() {
        String company = accessTokenOfNewCompany("hr@acme.eu");
        Long id = createJob(company, jobFields());
        String user = accessTokenOfNewUser("anna@example.com");

        assertThat(publish(user, id)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(close(user, id)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(deleteWithToken("/api/v1/jobs/" + id, user)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private MvcTestResult publish(String token, Long id) {
        return postJsonWithToken("/api/v1/jobs/" + id + "/publish", token, "").exchange();
    }

    private MvcTestResult close(String token, Long id) {
        return postJsonWithToken("/api/v1/jobs/" + id + "/close", token, "").exchange();
    }
}
