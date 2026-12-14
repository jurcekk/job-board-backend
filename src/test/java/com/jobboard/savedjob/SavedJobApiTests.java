package com.jobboard.savedjob;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SavedJobApiTests extends ApiTestBase {

    private static final String SAVED = "/api/v1/users/me/saved-jobs";

    private String company;
    private String anna;

    @BeforeEach
    void companyAndUser() {
        company = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(company);
        anna = accessTokenOfNewUser("anna@example.com");
    }

    @Test
    void savesJobsAndListsThemNewestFirst() {
        Long first = publishedJob(company, titled("First"));
        Long second = publishedJob(company, titled("Second"));

        assertThat(save(first)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(save(second)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken(SAVED, anna))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"job": {"id": %d, "title": "Second", "company": {"name": "Acme"}}},
                         {"job": {"id": %d, "title": "First"}}]
                        """.formatted(second, first));
    }

    @Test
    void savingTwiceKeepsOneEntry() {
        Long job = publishedJob(company, jobFields());

        save(job);
        assertThat(save(job)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken(SAVED, anna)).bodyJson().extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void removesAJobAndRemovingAgainIsFine() {
        Long job = publishedJob(company, jobFields());
        save(job);

        assertThat(deleteWithToken(SAVED + "/" + job, anna)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(deleteWithToken(SAVED + "/" + job, anna)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken(SAVED, anna)).bodyJson().isEqualTo("[]");
    }

    @Test
    void onlyPublicJobsCanBeSaved() {
        Long draft = createJob(company, jobFields());

        assertThat(save(draft)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(save(999_999L)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void closedJobsStayOnTheListAndDeletedOnesDisappear() {
        Long closed = publishedJob(company, titled("Closed later"));
        Long deleted = publishedJob(company, titled("Deleted later"));
        save(closed);
        save(deleted);
        postJsonWithToken("/api/v1/jobs/" + closed + "/close", company, "").exchange();
        deleteWithToken("/api/v1/jobs/" + deleted, company).exchange();

        assertThat(getWithToken(SAVED, anna)).bodyJson().isLenientlyEqualTo("""
                [{"job": {"title": "Closed later", "status": "CLOSED"}}]
                """);
    }

    @Test
    void eachUserHasTheirOwnList() {
        save(publishedJob(company, jobFields()));
        String marko = accessTokenOfNewUser("marko@example.com");

        assertThat(getWithToken(SAVED, marko)).bodyJson().isEqualTo("[]");
    }

    @Test
    void companiesHaveNoSavedJobs() {
        assertThat(getWithToken(SAVED, company)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private MvcTestResult save(Long jobId) {
        return mvc.put().uri(SAVED + "/" + jobId).header("Authorization", "Bearer " + anna).exchange();
    }

    private Map<String, Object> titled(String title) {
        Map<String, Object> job = jobFields();
        job.put("title", title);
        return job;
    }
}
