package com.jobboard.job;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What anyone, logged in or not, can see of jobs and companies. */
class PublicJobApiTests extends ApiTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AccountRepository accounts;

    private String acme;

    @BeforeEach
    void aCompanyWithACompleteProfile() {
        acme = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(acme);
    }

    @Test
    void anyoneCanReadAPublishedJob() {
        Long id = publishedJob(acme, jobFields());

        assertThat(mvc.get().uri("/api/v1/jobs/" + id))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"id": %d, "title": "Java Developer", "status": "PUBLISHED",
                         "company": {"id": %d, "name": "Acme"}, "skills": ["Java", "Spring Boot"]}
                        """.formatted(id, acmeId()));
    }

    @Test
    void draftsClosedExpiredAndDeletedJobsAreHiddenFromEveryoneElse() {
        Long draft = createJob(acme, jobFields());
        Long closed = publishedJob(acme, jobFields());
        postJsonWithToken("/api/v1/jobs/" + closed + "/close", acme, "").exchange();
        Long expired = publishedJob(acme, jobFields());
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().minusDays(1).toString(), expired);
        Long deleted = publishedJob(acme, jobFields());
        deleteWithToken("/api/v1/jobs/" + deleted, acme).exchange();
        String otherCompany = accessTokenOfNewCompany("jobs@other.eu");
        String user = accessTokenOfNewUser("anna@example.com");

        for (Long id : new Long[]{draft, closed, expired, deleted}) {
            assertThat(mvc.get().uri("/api/v1/jobs/" + id)).as("anonymous, job %d", id).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(getWithToken("/api/v1/jobs/" + id, otherCompany)).as("other company").hasStatus(HttpStatus.NOT_FOUND);
            assertThat(getWithToken("/api/v1/jobs/" + id, user)).as("user").hasStatus(HttpStatus.NOT_FOUND);
        }
    }

    @Test
    void theCompanyPreviewsItsOwnHiddenJobs() {
        Long draft = createJob(acme, jobFields());
        Long expired = publishedJob(acme, jobFields());
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().minusDays(1).toString(), expired);
        Long deleted = createJob(acme, jobFields());
        deleteWithToken("/api/v1/jobs/" + deleted, acme).exchange();

        assertThat(getWithToken("/api/v1/jobs/" + draft, acme))
                .hasStatus(HttpStatus.OK).bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
        assertThat(getWithToken("/api/v1/jobs/" + expired, acme)).hasStatus(HttpStatus.OK);
        assertThat(getWithToken("/api/v1/jobs/" + deleted, acme)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aJobThatExpiresTodayIsStillShown() {
        Long id = publishedJob(acme, jobFields());
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().toString(), id);

        assertThat(mvc.get().uri("/api/v1/jobs/" + id)).hasStatus(HttpStatus.OK);
    }

    @Test
    void theCompanyPageShowsTheProfileWithoutTheEmail() {
        assertThat(mvc.get().uri("/api/v1/companies/" + acmeId()))
                .hasStatus(HttpStatus.OK)
                .bodyJson().satisfies(json -> {
                    assertThat(json).isLenientlyEqualTo("""
                            {"id": %d, "name": "Acme", "description": "We build rockets.", "country": "DE",
                             "logoUrl": null}
                            """.formatted(acmeId()));
                    assertThat(json).doesNotHavePath("$.email");
                });
        assertThat(mvc.get().uri("/api/v1/companies/999999")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theCompanyPageListsOnlyPublicJobsNewestFirst() {
        Map<String, Object> older = jobFields();
        older.put("title", "Older");
        Map<String, Object> newer = jobFields();
        newer.put("title", "Newer");
        publishedJob(acme, older);
        publishedJob(acme, newer);
        createJob(acme, jobFields()); // a draft

        assertThat(mvc.get().uri("/api/v1/companies/" + acmeId() + "/jobs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"title": "Newer"}, {"title": "Older"}]
                        """);
        assertThat(mvc.get().uri("/api/v1/companies/999999/jobs")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aBrokenTokenIsRefusedEvenOnAPublicPage() {
        Long id = publishedJob(acme, jobFields());

        assertThat(mvc.get().uri("/api/v1/jobs/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void meIsNotAPublicCompanyId() {
        String user = accessTokenOfNewUser("anna@example.com");

        assertThat(mvc.get().uri("/api/v1/companies/me")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(getWithToken("/api/v1/companies/me/jobs", user)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private Long acmeId() {
        return accounts.findByEmail("hr@acme.eu").orElseThrow().getId();
    }
}
