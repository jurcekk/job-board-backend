package com.jobboard.user;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import com.jobboard.reference.SkillRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class UserProfileApiTests extends ApiTestBase {

    private static final String ME = "/api/v1/users/me";
    private static final String MY_SKILLS = "/api/v1/users/me/skills";

    @Autowired
    private UserRepository users;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private SkillRepository skills;

    @Test
    void aNewUserHasAnEmptyPrivateProfile() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(getWithToken(ME, token))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "anna@example.com", "firstName": "Anna", "lastName": "Novak",
                         "headline": null, "bio": null, "phone": null, "city": null, "country": null,
                         "profilePublic": false, "skills": []}
                        """);
    }

    @Test
    void theWholeProfileCanBeUpdated() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(putJsonWithToken(ME, token, """
                {"firstName": " Ana ", "lastName": "Novak", "headline": "Backend developer",
                 "bio": "Java and Spring.", "phone": "+386 1 234 5678", "city": "Ljubljana",
                 "country": "si", "profilePublic": true}
                """))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"firstName": "Ana", "headline": "Backend developer", "phone": "+386 1 234 5678",
                         "city": "Ljubljana", "country": "SI", "profilePublic": true}
                        """);

        // Saved, not just echoed back.
        assertThat(getWithToken(ME, token))
                .bodyJson().isLenientlyEqualTo("""
                        {"firstName": "Ana", "bio": "Java and Spring.", "country": "SI", "profilePublic": true}
                        """);
    }

    @Test
    void fieldsLeftOutOrBlankAreCleared() {
        String token = accessTokenOfNewUser("anna@example.com");
        putJsonWithToken(ME, token, """
                {"firstName": "Anna", "lastName": "Novak", "headline": "Developer", "city": "Ljubljana",
                 "profilePublic": false}
                """).exchange();

        assertThat(putJsonWithToken(ME, token, """
                {"firstName": "Anna", "lastName": "Novak", "headline": "   ", "profilePublic": false}
                """))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"headline": null, "city": null}
                        """);
    }

    @Test
    void rejectsInvalidFields() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(putJsonWithToken(ME, token, """
                {"firstName": "", "lastName": "Novak", "phone": "call me", "country": "US"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("country", "firstName", "phone", "profilePublic");
    }

    @Test
    void everyUserGetsARandomPublicId() {
        accessTokenOfNewUser("anna@example.com");
        accessTokenOfNewUser("bob@example.com");

        assertThat(users.findAll())
                .extracting(User::getPublicId)
                .doesNotContainNull()
                .doesNotHaveDuplicates();
        // It's for talent search (M7) and isn't part of the user's own profile response.
        assertThat(getWithToken(ME, accessTokenFor("anna@example.com"))).bodyText().doesNotContain("publicId");
    }

    @Test
    void skillsAreCreatedOnFirstUseAndSorted() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(putSkills(token, """
                ["Java", "  Spring   Boot ", "docker", "JAVA"]
                """))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.skills").asArray().containsExactly("docker", "Java", "Spring Boot");

        assertThat(skills.count()).isEqualTo(3);
    }

    @Test
    void aSecondUserReusesAnExistingSkillWhateverTheCase() {
        putSkills(accessTokenOfNewUser("anna@example.com"), """
                ["Java"]
                """).exchange();

        assertThat(putSkills(accessTokenOfNewUser("bob@example.com"), """
                ["JAVA", "Kotlin"]
                """))
                .bodyJson().extractingPath("$.skills").asArray().containsExactly("Java", "Kotlin");
        assertThat(skills.count()).isEqualTo(2);
    }

    @Test
    void puttingSkillsReplacesTheOldOnes() {
        String token = accessTokenOfNewUser("anna@example.com");
        putSkills(token, """
                ["Java", "SQL"]
                """).exchange();

        assertThat(putSkills(token, """
                ["Kotlin"]
                """))
                .bodyJson().extractingPath("$.skills").asArray().containsExactly("Kotlin");
        // The old skills still exist for everyone else (and for autocomplete).
        assertThat(skills.findByName("Java")).isPresent();
    }

    @Test
    void rejectsBlankAndTooManySkills() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(putSkills(token, """
                ["Java", " "]
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("skills[1]");

        String thirtyOne = String.join(",", Collections.nCopies(31, "\"Java\""));
        assertThat(putSkills(token, "[" + thirtyOne + "]"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("skills");
    }

    @Test
    void deletingAUserRemovesTheirSkillLinksButNotTheSkills() {
        String token = accessTokenOfNewUser("anna@example.com");
        putSkills(token, """
                ["Java"]
                """).exchange();

        accounts.deleteAll(); // ON DELETE CASCADE: account → users → user_skills

        assertThat(users.count()).isZero();
        assertThat(skills.findByName("Java")).isPresent();
    }

    @Test
    void aCompanyCannotEditAUserProfile() {
        String companyToken = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(putSkills(companyToken, """
                ["Java"]
                """)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private MockMvcTester.MockMvcRequestBuilder putSkills(String token, String jsonArray) {
        return putJsonWithToken(MY_SKILLS, token, "{\"skills\": " + jsonArray.strip() + "}");
    }
}
