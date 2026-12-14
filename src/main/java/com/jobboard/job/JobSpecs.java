package com.jobboard.job;

import com.jobboard.common.Like;
import com.jobboard.common.Text;
import com.jobboard.reference.SkillService;
import com.jobboard.reference.SkillSpecs;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The pieces a job search is built from. A Specification is one condition, written with the JPA Criteria
 * API: Java objects instead of a query string. {@link #matching} picks the pieces for the filters that
 * were sent and joins them with AND, so 11 optional filters don't need 2^11 hand-written queries.
 */
final class JobSpecs {

    private JobSpecs() {
    }

    static Specification<JobPosting> matching(JobSearchRequest filters, LocalDate today) {
        List<Specification<JobPosting>> specs = new ArrayList<>();
        specs.add(isPublic(today));
        String q = Text.trimToNull(filters.q());
        if (q != null) {
            specs.add(textContains(q));
        }
        if (filters.country() != null) {
            specs.add(equal("country", Text.countryCode(filters.country())));
        }
        String city = Text.trimToNull(filters.city());
        if (city != null) {
            specs.add(equal("city", city)); // the column's collation ignores case: "berlin" finds "Berlin"
        }
        if (filters.workMode() != null) {
            specs.add(equal("workMode", filters.workMode()));
        }
        if (filters.employmentType() != null) {
            specs.add(equal("employmentType", filters.employmentType()));
        }
        if (filters.experienceLevel() != null) {
            specs.add(equal("experienceLevel", filters.experienceLevel()));
        }
        if (filters.categoryId() != null) {
            specs.add((job, query, cb) -> cb.equal(job.get("category").get("id"), filters.categoryId()));
        }
        if (filters.companyId() != null) {
            specs.add((job, query, cb) -> cb.equal(job.get("company").get("accountId"), filters.companyId()));
        }
        if (filters.skills() != null) {
            filters.skills().stream().map(SkillService::normalize).distinct()
                    .forEach(skill -> specs.add(SkillSpecs.hasSkill(skill)));
        }
        if (filters.minSalary() != null) {
            specs.add(salaryAtLeast(filters.salaryPeriod().toYearly(filters.minSalary())));
        }
        return Specification.allOf(specs);
    }

    /** The same rule as JobPostingRepository.findPublic: published, not deleted, not expired. */
    static Specification<JobPosting> isPublic(LocalDate today) {
        return (job, query, cb) -> cb.and(
                cb.equal(job.get("status"), JobStatus.PUBLISHED),
                cb.isNull(job.get("deletedAt")),
                cb.greaterThanOrEqualTo(job.get("expirationDate"), today));
    }

    /**
     * {@code title LIKE '%word%' OR description LIKE '%word%'}, with % and _ escaped (see Like). The table's
     * collation makes LIKE ignore case and accents. (A LIKE that starts with % can't use an index: fine
     * for thousands of jobs; a search engine comes after the MVP.)
     */
    static Specification<JobPosting> textContains(String text) {
        String pattern = Like.contains(text);
        return (job, query, cb) -> cb.or(
                cb.like(job.get("title"), pattern, Like.ESCAPE),
                cb.like(job.get("description"), pattern, Like.ESCAPE));
    }

    static Specification<JobPosting> salaryAtLeast(BigDecimal yearly) {
        return (job, query, cb) -> cb.greaterThanOrEqualTo(job.get("salaryMaxPerYear"), yearly);
    }

    private static Specification<JobPosting> equal(String attribute, Object value) {
        return (job, query, cb) -> cb.equal(job.get(attribute), value);
    }
}
