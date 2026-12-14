package com.jobboard.job;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Three public jobs that differ in every filter, published in this order (so "newest first" is 3, 2, 1):
 * <pre>
 *   1 Java Developer             Acme  HYBRID   Berlin, DE  FULL_TIME MID    Software  Java, Spring Boot   4,500/month = 54,000/year
 *   2 Data Analyst (100% remote) Other REMOTE   -, NL       PART_TIME JUNIOR Data      SQL, Python         40/hour     = 83,200/year
 *   3 Senior Java Engineer       Acme  ON_SITE  Munich, DE  FULL_TIME SENIOR Software  Java                90,000/year
 * </pre>
 * Plus a draft, a closed, an expired and a deleted "Java" job that must never show up.
 */
class JobSearchApiTests extends ApiTestBase {

    private static final String DEVELOPER = "Java Developer";
    private static final String ANALYST = "Data Analyst (100% remote)";
    private static final String ENGINEER = "Senior Java Engineer";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AccountRepository accounts;

    @BeforeEach
    void jobs() {
        String acme = accessTokenOfNewCompany("hr@acme.eu");
        completeCompanyProfile(acme);
        String other = accessTokenOfNewCompany("jobs@other.eu");
        completeCompanyProfile(other);

        publishedJob(acme, jobFields()); // Java Developer, as in jobFields()

        Map<String, Object> analyst = jobFields();
        analyst.put("title", ANALYST);
        analyst.put("description", "Dashboards all day.");
        analyst.put("workMode", "REMOTE");
        analyst.put("city", null);
        analyst.put("country", "NL");
        analyst.put("employmentType", "PART_TIME");
        analyst.put("experienceLevel", "JUNIOR");
        analyst.put("categoryId", categoryId("Data & Analytics"));
        analyst.put("skills", List.of("SQL", "Python"));
        analyst.put("salary", Map.of("min", 30, "max", 40, "currency", "EUR", "period", "HOUR"));
        publishedJob(other, analyst);

        Map<String, Object> engineer = jobFields();
        engineer.put("title", ENGINEER);
        engineer.put("workMode", "ON_SITE");
        engineer.put("city", "Munich");
        engineer.put("experienceLevel", "SENIOR");
        engineer.put("skills", List.of("Java"));
        engineer.put("salary", Map.of("min", 70_000, "max", 90_000, "currency", "EUR", "period", "YEAR"));
        publishedJob(acme, engineer);

        Map<String, Object> hidden = jobFields();
        hidden.put("title", "Java Draft");
        createJob(acme, hidden);
        hidden.put("title", "Java Closed");
        Long closed = publishedJob(acme, hidden);
        postJsonWithToken("/api/v1/jobs/" + closed + "/close", acme, "").exchange();
        hidden.put("title", "Java Expired");
        Long expired = publishedJob(acme, hidden);
        jdbc.update("UPDATE job_postings SET expiration_date = ? WHERE id = ?", today().minusDays(1).toString(), expired);
        hidden.put("title", "Java Deleted");
        Long deleted = publishedJob(acme, hidden);
        deleteWithToken("/api/v1/jobs/" + deleted, acme).exchange();
    }

    @Test
    void withoutFiltersAllPublicJobsComeNewestFirst() {
        MvcTestResult result = search();

        assertThat(result).bodyJson().isLenientlyEqualTo("""
                {"content": [{"title": "%s", "company": {"name": "Acme"}}, {"title": "%s"}, {"title": "%s"}],
                 "page": 0, "size": 20, "totalElements": 3, "totalPages": 1}
                """.formatted(ENGINEER, ANALYST, DEVELOPER));
    }

    @Test
    void searchesTitleAndDescriptionIgnoringCase() {
        assertThat(titles("q", "JAVA")).containsExactly(ENGINEER, DEVELOPER);
        assertThat(titles("q", "dashboards")).containsExactly(ANALYST);
        assertThat(titles("q", "kotlin")).isEmpty();
    }

    @Test
    void percentAndUnderscoreAreNotWildcards() {
        assertThat(titles("q", "%")).containsExactly(ANALYST);
        assertThat(titles("q", "100%")).containsExactly(ANALYST);
        assertThat(titles("q", "_")).isEmpty();
    }

    @Test
    void filtersByPlace() {
        assertThat(titles("country", "de")).containsExactly(ENGINEER, DEVELOPER);
        assertThat(titles("city", "berlin")).containsExactly(DEVELOPER);
        assertThat(titles("country", "DE", "city", "Munich")).containsExactly(ENGINEER);
        assertThat(titles("country", "NL", "city", "Munich")).isEmpty();
    }

    @Test
    void filtersByKindOfJob() {
        assertThat(titles("workMode", "REMOTE")).containsExactly(ANALYST);
        assertThat(titles("employmentType", "PART_TIME")).containsExactly(ANALYST);
        assertThat(titles("experienceLevel", "SENIOR")).containsExactly(ENGINEER);
        assertThat(titles("categoryId", categoryId("Data & Analytics").toString())).containsExactly(ANALYST);
        assertThat(titles("companyId", companyId("jobs@other.eu").toString())).containsExactly(ANALYST);
    }

    @Test
    void aJobMustHaveEverySkillAskedFor() {
        assertThat(titles("skills", "java")).containsExactly(ENGINEER, DEVELOPER);
        assertThat(titles("skills", "Java", "skills", " spring   boot ")).containsExactly(DEVELOPER);
        assertThat(titles("skills", "Java", "skills", "SQL")).isEmpty();
    }

    @Test
    void comparesSalariesPerYearWhateverThePeriod() {
        // 60,000 a year = 5,000 a month: matches 90,000/year and 40/hour (83,200/year), not 4,500/month.
        assertThat(titles("minSalary", "60000", "salaryPeriod", "YEAR")).containsExactly(ENGINEER, ANALYST);
        assertThat(titles("minSalary", "5000", "salaryPeriod", "MONTH")).containsExactly(ENGINEER, ANALYST);
        assertThat(titles("minSalary", "42", "salaryPeriod", "HOUR")).containsExactly(ENGINEER); // 87,360 a year
    }

    @Test
    void sortsByHighestSalary() {
        assertThat(titles("sort", "SALARY")).containsExactly(ENGINEER, ANALYST, DEVELOPER);
    }

    @Test
    void combinesFilters() {
        assertThat(titles("q", "java", "country", "DE", "experienceLevel", "MID")).containsExactly(DEVELOPER);
    }

    @Test
    void pagesThroughTheResults() {
        assertThat(search("size", "2")).bodyJson().isLenientlyEqualTo("""
                {"content": [{"title": "%s"}, {"title": "%s"}], "page": 0, "size": 2, "totalElements": 3, "totalPages": 2}
                """.formatted(ENGINEER, ANALYST));
        assertThat(search("size", "2", "page", "1")).bodyJson().isLenientlyEqualTo("""
                {"content": [{"title": "%s"}], "page": 1}
                """.formatted(DEVELOPER));
        assertThat(titles("size", "2", "page", "5")).isEmpty();
    }

    @Test
    void invalidParametersAreListed() {
        assertThat(search("size", "51", "country", "CH"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"errors": [
                          {"field": "country"},
                          {"field": "size", "message": "must be less than or equal to 50"}
                        ]}
                        """);
    }

    /**
     * A value that can't even be converted stops Spring from building the record, so the other rules
     * aren't checked yet: only the conversion error comes back.
     */
    @Test
    void aValueOfTheWrongTypeIsReportedAlone() {
        assertThat(search("workMode", "MOON", "size", "51"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isStrictlyEqualTo("""
                        {"title": "Invalid request", "status": 400, "detail": "One or more fields are invalid.",
                         "errors": [{"field": "workMode", "message": "has an invalid value"}]}
                        """);
    }

    @Test
    void aMinimumSalaryNeedsAPeriod() {
        assertThat(search("minSalary", "50000"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Send salaryPeriod (HOUR, MONTH or YEAR) together with minSalary.");
    }

    /** GET /api/v1/jobs with the given name/value pairs as query parameters, no token. */
    private MvcTestResult search(String... params) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.get().uri("/api/v1/jobs");
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return request.exchange();
    }

    private List<String> titles(String... params) {
        MvcTestResult result = search(params);
        assertThat(result).hasStatus(HttpStatus.OK);
        return jsonValue(result, "$.content[*].title");
    }

    private Long companyId(String email) {
        return accounts.findByEmail(email).orElseThrow().getId();
    }
}
