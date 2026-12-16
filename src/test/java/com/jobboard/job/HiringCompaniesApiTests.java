package com.jobboard.job;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** GET /api/v1/companies: the companies that are hiring, and GET /companies/me/jobs's applicant counts. */
class HiringCompaniesApiTests extends ApiTestBase {

    @Test
    void listsCompaniesWithOpenJobsTheMostFirst() {
        String acme = companyWithProfile("hr@acme.eu", "Acme");
        String globex = companyWithProfile("jobs@globex.eu", "Globex");
        String initech = companyWithProfile("hr@initech.eu", "Initech");
        publishedJob(acme, jobFields());
        publishedJob(globex, jobFields());
        publishedJob(globex, jobFields());
        createJob(initech, jobFields()); // a draft: Initech isn't hiring yet

        assertThat(mvc.get().uri("/api/v1/companies"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"content": [
                          {"name": "Globex", "openJobs": 2, "city": "Berlin", "country": "DE", "logoUrl": null},
                          {"name": "Acme", "openJobs": 1}
                         ],
                         "page": 0, "size": 20, "totalElements": 2, "totalPages": 1}
                        """);
    }

    @Test
    void closedJobsAndClosedCompaniesDontCount() {
        String acme = companyWithProfile("hr@acme.eu", "Acme");
        Long job = publishedJob(acme, jobFields());
        String globex = companyWithProfile("jobs@globex.eu", "Globex");
        publishedJob(globex, jobFields());
        assertThat(postJsonWithToken("/api/v1/jobs/" + job + "/close", acme, "")).hasStatus(HttpStatus.OK);
        assertThat(mvc.delete().uri("/api/v1/account").header("Authorization", "Bearer " + globex)
                .contentType("application/json").content("""
                        {"password": "%s"}
                        """.formatted(PASSWORD))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/api/v1/companies")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
    }

    @Test
    void searchesByNameAndPages() {
        for (String name : new String[]{"Northwind", "Northern Lights", "Southwind"}) {
            publishedJob(companyWithProfile(name.replace(" ", "").toLowerCase() + "@example.eu", name), jobFields());
        }

        assertThat(mvc.get().uri("/api/v1/companies?q=north&size=1"))
                .bodyJson().isLenientlyEqualTo("""
                        {"content": [{"name": "Northern Lights"}], "totalElements": 2, "totalPages": 2}
                        """);
        assertThat(mvc.get().uri("/api/v1/companies?q=100%25")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
        assertThat(mvc.get().uri("/api/v1/companies?size=51")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theCompanysJobListCountsApplicantsAndNewOnes() {
        String acme = companyWithProfile("hr@acme.eu", "Acme");
        Long popular = publishedJob(acme, jobFields());
        Map<String, Object> other = jobFields();
        other.put("title", "Quiet job");
        publishedJob(acme, other);
        Long seen = apply(popular, "anna@example.com");
        apply(popular, "marko@example.com");
        Long withdrawn = apply(popular, "eva@example.com");
        assertThat(getWithToken("/api/v1/applications/" + seen, acme)).hasStatus(HttpStatus.OK); // opening it = seen
        assertThat(postJsonWithToken("/api/v1/applications/" + withdrawn + "/withdraw", accessTokenFor("eva@example.com"), ""))
                .hasStatus(HttpStatus.OK);

        assertThat(getWithToken("/api/v1/companies/me/jobs", acme))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"title": "Quiet job", "applicantCount": 0, "newApplicantCount": 0},
                         {"id": %d, "title": "Java Developer", "applicantCount": 2, "newApplicantCount": 1}]
                        """.formatted(popular));
    }

    private String companyWithProfile(String email, String name) {
        String token = accessTokenOfNewCompany(email);
        assertThat(putJsonWithToken("/api/v1/companies/me", token, """
                {"name": "%s", "description": "We build things.", "city": "Berlin", "country": "DE"}
                """.formatted(name))).hasStatus(HttpStatus.OK);
        return token;
    }

    private Long apply(Long jobId, String email) {
        String token = accessTokenOfNewUser(email);
        uploadCv(token, "cv.pdf");
        Number id = jsonValue(postJsonWithToken("/api/v1/jobs/" + jobId + "/applications", token, "{}").exchange(), "$.id");
        return id.longValue();
    }
}
