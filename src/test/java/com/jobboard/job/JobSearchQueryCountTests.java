package com.jobboard.job;

import com.jobboard.ApiTestBase;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards against the "N+1 problem": one query for a page of jobs, then one more query per job for its
 * company and category. Hibernate's statistics count the SQL statements actually sent.
 */
class JobSearchQueryCountTests extends ApiTestBase {

    private static final List<String> CATEGORIES = List.of("Software Development", "Data & Analytics",
            "Design & UX", "Product Management", "Sales & Business Development");

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void aPageOfJobsTakesTwoQueriesHoweverManyCompaniesItShows() {
        for (int i = 0; i < CATEGORIES.size(); i++) {
            String company = accessTokenOfNewCompany("hr" + i + "@company.eu");
            completeCompanyProfile(company);
            Map<String, Object> job = jobFields();
            job.put("categoryId", categoryId(CATEGORIES.get(i)));
            publishedJob(company, job);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        // Without the fix this took 11 statements: 1 for the page + 5 companies + 5 categories.
        statistics.clear();
        assertThat(mvc.get().uri("/api/v1/jobs"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.totalElements").isEqualTo(5);
        // 1: the jobs joined with their companies and categories. No COUNT(*): a first page with fewer
        // rows than its size already tells Spring Data the total.
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);

        statistics.clear();
        assertThat(mvc.get().uri("/api/v1/jobs").param("size", "2")).hasStatus(HttpStatus.OK);
        // A full page can't know the total: the page + a SELECT COUNT(*).
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }
}
