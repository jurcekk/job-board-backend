package com.jobboard.deletion;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Acme has two public jobs and a logo. Anna has a public profile with experience and skills, a CV, an
 * application to the first job (with an older CV), a saved job and an invitation to the second job.
 */
class AccountDeletionApiTests extends ApiTestBase {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

    @Autowired
    private JdbcTemplate jdbc;

    private String company;
    private Long companyId;
    private Long firstJob;
    private Long secondJob;
    private String anna;
    private Long annaId;

    @BeforeEach
    void aCompanyAndAnApplicant() {
        company = accessTokenOfNewCompany("hr@acme.eu");
        companyId = accountId("hr@acme.eu");
        completeCompanyProfile(company);
        assertThat(uploadWithToken("/api/v1/companies/me/logo", company,
                new MockMultipartFile("file", "acme.png", "image/png", PNG))).hasStatus(HttpStatus.OK);
        firstJob = publishedJob(company, jobFields());
        secondJob = publishedJob(company, jobFields());

        anna = accessTokenOfNewUser("anna@example.com");
        annaId = accountId("anna@example.com");
        assertThat(putJsonWithToken("/api/v1/users/me", anna, """
                {"firstName": "Anna", "lastName": "Novak", "headline": "Backend developer", "profilePublic": true}
                """)).hasStatus(HttpStatus.OK);
        assertThat(putJsonWithToken("/api/v1/users/me/skills", anna, """
                {"skills": ["Java"]}
                """)).hasStatus(HttpStatus.OK);
        assertThat(postJsonWithToken("/api/v1/users/me/experiences", anna, """
                {"jobTitle": "Java Developer", "companyName": "Beta d.o.o.", "startDate": "2021-01-01"}
                """)).hasStatus(HttpStatus.CREATED);
        uploadCv(anna, "old-cv.pdf");
        assertThat(postJsonWithToken("/api/v1/jobs/" + firstJob + "/applications", anna, "{}"))
                .hasStatus(HttpStatus.CREATED);
        uploadCv(anna, "new-cv.pdf"); // the application keeps the old one: 2 CV files now
        assertThat(putJsonWithToken("/api/v1/users/me/saved-jobs/" + secondJob, anna, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        String publicId = jdbc.queryForObject("SELECT public_id FROM users WHERE account_id = ?", String.class, annaId);
        assertThat(postJsonWithToken("/api/v1/talent/" + publicId + "/invitations", company, """
                {"jobId": %d}
                """.formatted(secondJob))).hasStatus(HttpStatus.CREATED);

        assertThat(uploadedFiles()).hasSize(3); // logo + 2 CVs
    }

    @Test
    void deletingAUserErasesAllTheirDataAndFiles() {
        assertThat(deleteAccount(anna, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        for (String table : List.of("users", "work_experiences", "user_skills", "job_applications", "saved_jobs",
                "talent_invitations")) {
            String column = table.equals("users") ? "account_id" : "user_id";
            assertThat(rows(table, column, annaId)).as(table).isZero();
        }
        assertThat(rows("accounts", "id", annaId)).isZero();
        assertThat(rows("account_tokens", "account_id", annaId)).isZero();
        assertThat(rows("stored_files", "owner_account_id", annaId)).isZero();
        assertThat(uploadedFiles()).hasSize(1); // only Acme's logo is left

        // The company no longer sees her application or invitation.
        assertThat(getWithToken("/api/v1/jobs/" + firstJob + "/applications", company)).bodyJson().isEqualTo("[]");
        assertThat(getWithToken("/api/v1/companies/me/invitations", company)).bodyJson().isEqualTo("[]");
    }

    @Test
    void aDeletedUserCantLogInButTheEmailCanRegisterAgain() {
        deleteAccount(anna, PASSWORD);

        assertThat(getWithToken("/api/v1/users/me", anna)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("anna@example.com", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(accessTokenOfNewUser("anna@example.com")).isNotBlank();
    }

    @Test
    void deletingACompanyHidesItAndItsJobs() {
        assertThat(deleteAccount(company, PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/api/v1/companies/" + companyId)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/companies/" + companyId + "/jobs")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/companies/" + companyId + "/logo")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/jobs/" + firstJob)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/jobs")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
        assertThat(uploadedFiles()).hasSize(2); // the logo is gone, Anna's CVs stay

        Map<String, Object> account = jdbc.queryForMap(
                "SELECT email, password_hash, deleted_at FROM accounts WHERE id = ?", companyId);
        assertThat(account.get("email")).isEqualTo("deleted-" + companyId);
        assertThat(account.get("password_hash")).isNull();
        assertThat(account.get("deleted_at")).isNotNull();
        assertThat(rows("job_postings", "company_id", companyId)).isEqualTo(2); // still there, marked deleted
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM job_postings WHERE company_id = ? AND deleted_at IS NULL",
                Integer.class, companyId)).isZero();
    }

    @Test
    void applicantsStillSeeTheCompanyNameWithJobRemoved() {
        deleteAccount(company, PASSWORD);

        assertThat(getWithToken("/api/v1/users/me/applications", anna)).bodyJson().isLenientlyEqualTo("""
                [{"job": {"id": null, "title": null, "company": {"name": "Acme", "logoUrl": null}, "removed": true},
                  "status": "APPLIED"}]
                """);
        assertThat(getWithToken("/api/v1/users/me/invitations", anna)).bodyJson()
                .extractingPath("$[0].job.removed").isEqualTo(true);
        assertThat(getWithToken("/api/v1/users/me/saved-jobs", anna)).bodyJson().isEqualTo("[]");
    }

    @Test
    void aDeletedCompanyCantUseItsTokenOrLogInButTheEmailCanRegisterAgain() {
        deleteAccount(company, PASSWORD);

        assertThat(getWithToken("/api/v1/companies/me", company)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(postJsonWithToken("/api/v1/jobs", company, toJson(jobFields()))).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("hr@acme.eu", PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("deleted-" + companyId, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);

        String newAcme = accessTokenOfNewCompany("hr@acme.eu");
        assertThat(getWithToken("/api/v1/companies/me/jobs", newAcme)).bodyJson().isEqualTo("[]");
    }

    @Test
    void theRightPasswordIsRequired() {
        assertThat(deleteAccount(anna, "wrong-password"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("The password is wrong.");
        assertThat(deleteAccount(anna, "")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.delete().uri("/api/v1/account")).hasStatus(HttpStatus.UNAUTHORIZED);

        assertThat(getWithToken("/api/v1/users/me", anna)).hasStatus(HttpStatus.OK);
        assertThat(uploadedFiles()).hasSize(3);
    }

    private MvcTestResult deleteAccount(String token, String password) {
        return deleteWithToken("/api/v1/account", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(toJson(Map.of("password", password)))
                .exchange();
    }

    private Long accountId(String email) {
        return jdbc.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, email);
    }

    /** Table and column names come from this class only, never from outside: safe to put in the SQL. */
    private int rows(String table, String column, Long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, id);
    }
}
