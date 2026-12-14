package com.jobboard.dev;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import com.jobboard.company.CompanyRepository;
import com.jobboard.job.JobPostingRepository;
import com.jobboard.reference.CategoryRepository;
import com.jobboard.reference.IndustryRepository;
import com.jobboard.reference.SkillService;
import com.jobboard.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The seeder is switched off in tests (app.dev-data.enabled=false), so this test builds one by hand and
 * runs it in a transaction, as Spring would on startup.
 */
class DevDataSeederTests extends ApiTestBase {

    @Autowired private AccountRepository accounts;
    @Autowired private CompanyRepository companies;
    @Autowired private UserRepository users;
    @Autowired private JobPostingRepository jobs;
    @Autowired private CategoryRepository categories;
    @Autowired private IndustryRepository industries;
    @Autowired private SkillService skillService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Clock clock;
    @Autowired private PlatformTransactionManager transactionManager;

    private DevDataSeeder seeder;

    @BeforeEach
    void seeder() {
        seeder = new DevDataSeeder(accounts, companies, users, jobs, categories, industries, skillService,
                passwordEncoder, clock);
    }

    @Test
    void fillsTheDatabaseWithJobsToSearch() {
        seed();

        assertThat(jobs.count()).isEqualTo(DevDataSeeder.JOB_COUNT);
        assertThat(mvc.get().uri("/api/v1/jobs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.totalElements").asNumber().satisfies(total ->
                        // most are public; drafts, closed, deleted and expired ones aren't
                        assertThat(total.intValue()).isBetween(DevDataSeeder.JOB_COUNT * 3 / 4, DevDataSeeder.JOB_COUNT - 1));
        assertThat(mvc.get().uri("/api/v1/jobs").param("country", "SI").param("skills", "SAP"))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void theSampleAccountsCanLogIn() {
        seed();

        assertThat(login("hr@northwind.example", DevDataSeeder.PASSWORD)).hasStatus(HttpStatus.OK);
        assertThat(login("anna@jobseeker.example", DevDataSeeder.PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    void runsOnlyOnce() {
        seed();
        seed();

        assertThat(jobs.count()).isEqualTo(DevDataSeeder.JOB_COUNT);
        assertThat(companies.count()).isEqualTo(10);
    }

    private void seed() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> seeder.run(null));
    }
}
