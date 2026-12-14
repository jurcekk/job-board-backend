package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import com.jobboard.company.CompanyRepository;
import com.jobboard.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class RegistrationApiTests extends ApiTestBase {

    private static final String USER_URL = "/api/v1/auth/register/user";
    private static final String COMPANY_URL = "/api/v1/auth/register/company";

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private UserRepository users;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registersAUser() {
        assertThat(postJson(USER_URL, """
                {"email": "Anna@Example.com", "password": "correct-horse", "firstName": "Anna", "lastName": "Novak"}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "anna@example.com", "role": "USER", "emailVerified": false}
                        """);

        Account account = accounts.findByEmail("anna@example.com").orElseThrow();
        assertThat(account.getRole()).isEqualTo(Role.USER);
        assertThat(account.getPasswordHash()).isNotEqualTo("correct-horse");
        assertThat(passwordEncoder.matches("correct-horse", account.getPasswordHash())).isTrue();
        assertThat(users.findById(account.getId())).hasValueSatisfying(user -> {
            assertThat(user.getFirstName()).isEqualTo("Anna");
            assertThat(user.getLastName()).isEqualTo("Novak");
        });
    }

    @Test
    void registersACompany() {
        assertThat(postJson(COMPANY_URL, """
                {"email": "hr@acme.eu", "password": "correct-horse", "name": "Acme"}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "hr@acme.eu", "role": "COMPANY", "emailVerified": false}
                        """);

        Account account = accounts.findByEmail("hr@acme.eu").orElseThrow();
        assertThat(companies.findById(account.getId()))
                .hasValueSatisfying(company -> assertThat(company.getName()).isEqualTo("Acme"));
    }

    @Test
    void neverReturnsThePasswordOrItsHash() {
        assertThat(postJson(USER_URL, """
                {"email": "anna@example.com", "password": "correct-horse", "firstName": "Anna", "lastName": "Novak"}
                """))
                .hasStatus(HttpStatus.CREATED)
                .bodyText().doesNotContain("password", "correct-horse", "$2a$");
    }

    @Test
    void rejectsAnEmailThatIsAlreadyRegisteredWhateverItsCase() {
        postJson(USER_URL, """
                {"email": "anna@example.com", "password": "correct-horse", "firstName": "Anna", "lastName": "Novak"}
                """).exchange();

        assertThat(postJson(COMPANY_URL, """
                {"email": "ANNA@example.com", "password": "correct-horse", "name": "Acme"}
                """))
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("An account with this email already exists.");
    }

    @Test
    void rejectsInvalidFieldsAndListsEachOne() {
        assertThat(postJson(USER_URL, """
                {"email": "not-an-email", "password": "short", "firstName": "", "lastName": "Novak"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("email", "firstName", "password");

        assertThat(accounts.count()).isZero();
    }

    @Test
    void rejectsAPasswordLongerThan72Bytes() {
        String password = "č".repeat(37); // 37 characters, but 74 bytes

        assertThat(postJson(USER_URL, """
                {"email": "anna@example.com", "password": "%s", "firstName": "Anna", "lastName": "Novak"}
                """.formatted(password)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[0].message").asString().startsWith("is too long");
    }

    @Test
    void rejectsMissingFields() {
        assertThat(postJson(COMPANY_URL, "{}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("email", "name", "password");
    }

    @Test
    void rejectsBrokenJson() {
        assertThat(postJson(USER_URL, "{\"email\": "))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }
}
