package com.jobboard.user;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Work experience and education: create, list, update, delete, and only ever your own. */
class UserHistoryApiTests extends ApiTestBase {

    private static final String EXPERIENCES = "/api/v1/users/me/experiences";
    private static final String EDUCATIONS = "/api/v1/users/me/educations";

    @Autowired
    private WorkExperienceRepository experiences;

    @Autowired
    private EducationRepository educations;

    @Autowired
    private AccountRepository accounts;

    @Test
    void addsAWorkExperience() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(postJsonWithToken(EXPERIENCES, token, """
                {"jobTitle": "Backend Developer", "companyName": "Acme", "startDate": "2022-03-01",
                 "endDate": "2024-06-30", "description": "Built APIs."}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"jobTitle": "Backend Developer", "companyName": "Acme", "startDate": "2022-03-01",
                         "endDate": "2024-06-30", "description": "Built APIs."}
                        """);
    }

    @Test
    void listsWorkExperienceNewestFirstAndShowsItOnTheProfile() {
        String token = accessTokenOfNewUser("anna@example.com");
        addExperience(token, "Junior Developer", "2019-01-01", "2021-12-31");
        addExperience(token, "Senior Developer", "2024-01-01", null);
        addExperience(token, "Developer", "2022-01-01", "2023-12-31");

        assertThat(getWithToken(EXPERIENCES, token))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$[*].jobTitle").asArray()
                .containsExactly("Senior Developer", "Developer", "Junior Developer");
        assertThat(getWithToken("/api/v1/users/me", token))
                .bodyJson().extractingPath("$.experiences[*].jobTitle").asArray()
                .containsExactly("Senior Developer", "Developer", "Junior Developer");
    }

    @Test
    void updatesAndDeletesAWorkExperience() {
        String token = accessTokenOfNewUser("anna@example.com");
        Integer id = addExperience(token, "Developer", "2022-01-01", null);

        assertThat(putJsonWithToken(EXPERIENCES + "/" + id, token, """
                {"jobTitle": "Lead Developer", "companyName": "Acme", "startDate": "2022-01-01"}
                """))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.jobTitle").isEqualTo("Lead Developer");

        assertThat(deleteWithToken(EXPERIENCES + "/" + id, token)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(experiences.count()).isZero();
    }

    @Test
    void someoneElsesEntryLooksLikeItDoesNotExist() {
        String anna = accessTokenOfNewUser("anna@example.com");
        String bob = accessTokenOfNewUser("bob@example.com");
        Integer annasId = addExperience(anna, "Developer", "2022-01-01", null);

        assertThat(putJsonWithToken(EXPERIENCES + "/" + annasId, bob, """
                {"jobTitle": "Hacked", "companyName": "Evil", "startDate": "2022-01-01"}
                """))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(deleteWithToken(EXPERIENCES + "/" + annasId, bob)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(getWithToken(EXPERIENCES, bob)).bodyJson().extractingPath("$").asArray().isEmpty();

        assertThat(getWithToken(EXPERIENCES, anna))
                .bodyJson().extractingPath("$[0].jobTitle").isEqualTo("Developer");
    }

    @Test
    void theEndCannotBeBeforeTheStart() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(postJsonWithToken(EXPERIENCES, token, """
                {"jobTitle": "Developer", "companyName": "Acme", "startDate": "2024-01-01", "endDate": "2023-01-01"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().satisfies(body -> {
                    assertThat(body).extractingPath("$.errors[0].field").isEqualTo("endDate");
                    assertThat(body).extractingPath("$.errors[0].message").isEqualTo("must not be before the start date");
                });
    }

    @Test
    void aJobCannotStartInTheFuture() {
        String token = accessTokenOfNewUser("anna@example.com");
        String nextYear = LocalDate.now().plusYears(1).toString();

        assertThat(postJsonWithToken(EXPERIENCES, token, """
                {"jobTitle": "Developer", "companyName": "Acme", "startDate": "%s"}
                """.formatted(nextYear)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("startDate");
    }

    @Test
    void rejectsAMalformedDate() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(postJsonWithToken(EXPERIENCES, token, """
                {"jobTitle": "Developer", "companyName": "Acme", "startDate": "01.03.2022"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void addsUpdatesAndDeletesAnEducation() {
        String token = accessTokenOfNewUser("anna@example.com");

        MvcTestResult created = postJsonWithToken(EDUCATIONS, token, """
                {"school": "University of Ljubljana", "degree": "BSc", "fieldOfStudy": "Computer Science",
                 "startDate": "2015-10-01", "endDate": "2018-09-30"}
                """).exchange();
        assertThat(created).hasStatus(HttpStatus.CREATED);
        Integer id = jsonValue(created, "$.id");

        assertThat(putJsonWithToken(EDUCATIONS + "/" + id, token, """
                {"school": "University of Ljubljana", "degree": "MSc", "startDate": "2018-10-01"}
                """))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"degree": "MSc", "fieldOfStudy": null, "endDate": null}
                        """);
        assertThat(getWithToken("/api/v1/users/me", token))
                .bodyJson().extractingPath("$.educations[0].degree").isEqualTo("MSc");

        assertThat(deleteWithToken(EDUCATIONS + "/" + id, token)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(educations.count()).isZero();
    }

    @Test
    void anEducationMayEndInTheFuture() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(postJsonWithToken(EDUCATIONS, token, """
                {"school": "TU Wien", "startDate": "2024-10-01", "endDate": "%s"}
                """.formatted(LocalDate.now().plusYears(2))))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void deletingTheUserDeletesTheirHistory() {
        String token = accessTokenOfNewUser("anna@example.com");
        addExperience(token, "Developer", "2022-01-01", null);
        postJsonWithToken(EDUCATIONS, token, """
                {"school": "TU Wien", "startDate": "2018-10-01"}
                """).exchange();

        accounts.deleteAll();

        assertThat(experiences.count()).isZero();
        assertThat(educations.count()).isZero();
    }

    @Test
    void companiesHaveNoWorkHistory() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(getWithToken(EXPERIENCES, token)).hasStatus(HttpStatus.FORBIDDEN);
    }

    /** Adds an experience and returns its id. */
    private Integer addExperience(String token, String jobTitle, String startDate, String endDate) {
        String end = endDate == null ? "null" : "\"" + endDate + "\"";
        MvcTestResult result = postJsonWithToken(EXPERIENCES, token, """
                {"jobTitle": "%s", "companyName": "Acme", "startDate": "%s", "endDate": %s}
                """.formatted(jobTitle, startDate, end)).exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return jsonValue(result, "$.id");
    }
}
