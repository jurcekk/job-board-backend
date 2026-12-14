package com.jobboard.talent;

import com.jobboard.ApiTestBase;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Anna is public (Java, Ljubljana), Eva is public (Python, Berlin), Marko is private (Java).
 */
class TalentApiTests extends ApiTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private String company;

    @BeforeEach
    void candidates() {
        String anna = profile("anna@example.com", "Anna", "Novak", "Backend developer", "+386 40 123 456",
                "Ljubljana", "SI", true, "Java", "Spring Boot");
        assertThat(postJsonWithToken("/api/v1/users/me/experiences", anna, """
                {"jobTitle": "Java Developer", "companyName": "Acme d.o.o.", "startDate": "2021-01-01"}
                """)).hasStatus(HttpStatus.CREATED);
        uploadCv(anna, "anna-novak-cv.pdf");
        profile("eva@example.com", "Eva", "Schmidt", "Data analyst", null, "Berlin", "DE", true, "Python", "SQL");
        profile("marko@example.com", "Marko", "Horvat", "Java developer", null, "Zagreb", "HR", false, "Java");
        company = accessTokenOfNewCompany("hr@acme.eu");
    }

    @Test
    void findsOnlyPublicProfilesAndNeverShowsWhoTheyAre() {
        MvcTestResult result = search("skills", "java");

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"content": [{"publicId": "%s", "headline": "Backend developer", "city": "Ljubljana", "country": "SI",
                              "skills": ["Java", "Spring Boot"]}],
                 "totalElements": 1}
                """.formatted(publicId("anna@example.com")));
        assertThat(body(result)).doesNotContain("Anna", "Novak", "anna@example.com", "+386", "cv");
    }

    @Test
    void theProfileShowsExperienceButNotThePerson() {
        MvcTestResult result = getWithToken("/api/v1/talent/" + publicId("anna@example.com"), company).exchange();

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                {"headline": "Backend developer", "skills": ["Java", "Spring Boot"],
                 "experiences": [{"jobTitle": "Java Developer", "companyName": "Acme d.o.o."}], "educations": []}
                """);
        assertThat(body(result)).doesNotContain("Anna", "Novak", "anna@example.com", "+386", "anna-novak-cv");
    }

    @Test
    void aPrivateProfileCantBeFoundOrOpened() {
        assertThat(search("q", "developer")).bodyJson().extractingPath("$.content[*].headline")
                .isEqualTo(List.of("Backend developer"));
        assertThat(getWithToken("/api/v1/talent/" + publicId("marko@example.com"), company))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void filtersByPlaceAndSkills() {
        assertThat(search("country", "de")).bodyJson().extractingPath("$.content[*].headline")
                .isEqualTo(List.of("Data analyst"));
        assertThat(search("city", "ljubljana")).bodyJson().extractingPath("$.content[*].headline")
                .isEqualTo(List.of("Backend developer"));
        assertThat(search("skills", "Python", "skills", "sql")).bodyJson().extractingPath("$.content[*].headline")
                .isEqualTo(List.of("Data analyst"));
        assertThat(search("skills", "Java", "skills", "Python")).bodyJson().extractingPath("$.totalElements")
                .isEqualTo(0);
    }

    @Test
    void newestMembersComeFirst() {
        assertThat(search()).bodyJson().extractingPath("$.content[*].headline")
                .isEqualTo(List.of("Data analyst", "Backend developer"));
    }

    @Test
    void aMalformedOrUnknownIdIsRefused() {
        assertThat(getWithToken("/api/v1/talent/not-a-uuid", company)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(getWithToken("/api/v1/talent/00000000-0000-4000-8000-000000000000", company))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void onlyCompaniesSearchTalent() {
        String user = accessTokenFor("eva@example.com");

        assertThat(getWithToken("/api/v1/talent", user)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/talent")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void skillsOfAWholePageLoadInOneQuery() {
        for (int i = 0; i < 4; i++) {
            profile("dev" + i + "@example.com", "Dev", "Number" + i, "Developer " + i, null, "Vienna", "AT", true,
                    "Go", "Rust");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        assertThat(search()).bodyJson().extractingPath("$.totalElements").isEqualTo(6);

        // 1 to check the token's account still exists (SecurityConfig.jwtDecoder) + 1 for the page of users
        // + 1 for all their skills (@BatchSize), not 1 + 1 + 6.
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
    }

    /** Registers a user, fills in the profile and skills, and returns the user's token. */
    private String profile(String email, String firstName, String lastName, String headline, String phone,
                           String city, String country, boolean isPublic, String... skills) {
        String token = accessTokenOfNewUser(email);
        Map<String, Object> fields = new HashMap<>();
        fields.put("firstName", firstName);
        fields.put("lastName", lastName);
        fields.put("headline", headline);
        fields.put("phone", phone);
        fields.put("city", city);
        fields.put("country", country);
        fields.put("profilePublic", isPublic);
        assertThat(putJsonWithToken("/api/v1/users/me", token, toJson(fields))).hasStatus(HttpStatus.OK);
        assertThat(putJsonWithToken("/api/v1/users/me/skills", token, toJson(Map.of("skills", List.of(skills)))))
                .hasStatus(HttpStatus.OK);
        return token;
    }

    private MvcTestResult search(String... params) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.get().uri("/api/v1/talent")
                .header("Authorization", "Bearer " + company);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return request.exchange();
    }

    private String publicId(String email) {
        return jdbc.queryForObject(
                "SELECT u.public_id FROM users u JOIN accounts a ON a.id = u.account_id WHERE a.email = ?",
                String.class, email);
    }

    private static String body(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
