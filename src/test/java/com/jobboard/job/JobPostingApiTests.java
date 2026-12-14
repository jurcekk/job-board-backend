package com.jobboard.job;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Creating and editing jobs, and the company's own list. */
class JobPostingApiTests extends ApiTestBase {

    private static final String JOBS = "/api/v1/jobs";
    private static final String MY_JOBS = "/api/v1/companies/me/jobs";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aNewJobIsADraft() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("skills", List.of("Spring Boot", "java", "Java"));
        job.put("country", "de");

        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"company": {"name": "Acme", "logoUrl": null},
                         "title": "Java Developer", "description": "## About the job\\nWe build **APIs**.",
                         "workMode": "HYBRID", "employmentType": "FULL_TIME", "experienceLevel": "MID",
                         "category": {"name": "Software Development"},
                         "skills": ["java", "Spring Boot"],
                         "salary": {"min": 3000.00, "max": 4500.00, "currency": "EUR", "period": "MONTH"},
                         "city": "Berlin", "country": "DE",
                         "status": "DRAFT", "expirationDate": "%s", "publishedAt": null}
                        """.formatted(today().plusDays(30)));
    }

    @Test
    void theCompanySeesOnlyItsOwnJobsNewestFirst() {
        String acme = accessTokenOfNewCompany("hr@acme.eu");
        String other = accessTokenOfNewCompany("jobs@other.eu");
        Map<String, Object> first = jobFields();
        first.put("title", "First");
        Map<String, Object> second = jobFields();
        second.put("title", "Second");
        createJob(acme, first);
        createJob(acme, second);
        createJob(other, jobFields());

        assertThat(getWithToken(MY_JOBS, acme))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        [{"title": "Second", "status": "DRAFT"}, {"title": "First", "status": "DRAFT"}]
                        """);
    }

    @Test
    void putReplacesTheWholeJob() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Long id = createJob(token, jobFields());
        Map<String, Object> changed = jobFields();
        changed.put("title", "Senior Java Developer");
        changed.put("workMode", "REMOTE");
        changed.put("city", null);
        changed.put("skills", List.of("Kotlin"));
        changed.put("categoryId", categoryId("Data & Analytics"));

        assertThat(putJsonWithToken(JOBS + "/" + id, token, toJson(changed)))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"id": %d, "title": "Senior Java Developer", "workMode": "REMOTE", "city": null,
                         "skills": ["Kotlin"], "category": {"name": "Data & Analytics"}, "status": "DRAFT"}
                        """.formatted(id));
    }

    @Test
    void anotherCompanysJobCannotBeChanged() {
        Long id = createJob(accessTokenOfNewCompany("hr@acme.eu"), jobFields());
        String other = accessTokenOfNewCompany("jobs@other.eu");

        assertThat(putJsonWithToken(JOBS + "/" + id, other, toJson(jobFields())))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void onlyCompaniesCanCreateJobs() {
        String user = accessTokenOfNewUser("anna@example.com");

        assertThat(postJsonWithToken(JOBS, user, toJson(jobFields()))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(postJson(JOBS, toJson(jobFields()))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void missingFieldsAreListed() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(postJsonWithToken(JOBS, token, "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactlyInAnyOrder(
                        "categoryId", "country", "description", "employmentType", "expirationDate",
                        "experienceLevel", "salary", "title", "workMode");
    }

    @Test
    void onSiteAndHybridJobsNeedACity() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("workMode", "ON_SITE");
        job.put("city", " ");

        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"errors": [{"field": "city", "message": "is required for on-site and hybrid jobs"}]}
                        """);

        job.put("workMode", "REMOTE");
        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.city").isNull();
    }

    @Test
    void theSalaryMustBeAnEurRangeFromLowToHigh() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("salary", Map.of("min", 5000, "max", 4000.5, "currency", "USD", "period", "MONTH"));

        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"errors": [
                          {"field": "salary.currency", "message": "only EUR is supported"},
                          {"field": "salary.max", "message": "must not be lower than the minimum"}
                        ]}
                        """);
    }

    @Test
    void theCountryMustBeInTheEu() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("country", "CH");

        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[0].field").isEqualTo("country");
    }

    @Test
    void theExpirationDateIsBetweenTomorrowAnd60DaysAhead() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();

        job.put("expirationDate", today().toString());
        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").asString().startsWith("The expiration date must be between");

        job.put("expirationDate", today().plusDays(61).toString());
        assertThat(postJsonWithToken(JOBS, token, toJson(job))).hasStatus(HttpStatus.BAD_REQUEST);

        job.put("expirationDate", today().plusDays(1).toString());
        assertThat(postJsonWithToken(JOBS, token, toJson(job))).hasStatus(HttpStatus.CREATED);
        job.put("expirationDate", today().plusDays(60).toString());
        assertThat(postJsonWithToken(JOBS, token, toJson(job))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void anUnchangedExpirationDateIsNotCheckedAgain() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Long id = createJob(token, jobFields());
        String yesterday = today().minusDays(1).toString();
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", yesterday, id); // time passed
        Map<String, Object> job = jobFields();
        job.put("expirationDate", yesterday);
        job.put("title", "Fixed typo");

        assertThat(putJsonWithToken(JOBS + "/" + id, token, toJson(job))).hasStatus(HttpStatus.OK);
    }

    @Test
    void anUnknownCategoryIsRefused() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("categoryId", 999_999);

        assertThat(postJsonWithToken(JOBS, token, toJson(job)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("Unknown category: 999999.");
    }

    @Test
    void aLongMarkdownDescriptionFits() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Map<String, Object> job = jobFields();
        job.put("description", "€".repeat(20_000)); // 3 bytes each in UTF-8: 60,000 bytes

        assertThat(postJsonWithToken(JOBS, token, toJson(job))).hasStatus(HttpStatus.CREATED);

        job.put("description", "€".repeat(20_001));
        assertThat(postJsonWithToken(JOBS, token, toJson(job))).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
