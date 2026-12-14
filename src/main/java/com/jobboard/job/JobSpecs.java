package com.jobboard.job;

import com.jobboard.common.Text;
import com.jobboard.reference.Skill;
import com.jobboard.reference.SkillService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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

    /** The escape character for LIKE patterns (see {@link #textContains}). */
    private static final char ESCAPE = '!';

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
            filters.skills().stream().map(SkillService::normalize).distinct().forEach(skill -> specs.add(hasSkill(skill)));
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
     * {@code title LIKE '%word%' OR description LIKE '%word%'}. In LIKE, % and _ are wildcards, so a search
     * for "100%" would match everything; escaping them (with !) makes them plain characters. The table's
     * collation makes LIKE ignore case and accents. (A LIKE that starts with % can't use an index: fine
     * for thousands of jobs; a search engine comes after the MVP.)
     */
    static Specification<JobPosting> textContains(String text) {
        String pattern = "%" + escapeLike(text) + "%";
        return (job, query, cb) -> cb.or(
                cb.like(job.get("title"), pattern, ESCAPE),
                cb.like(job.get("description"), pattern, ESCAPE));
    }

    /**
     * {@code EXISTS (SELECT ... FROM job_posting_skills JOIN skills WHERE same job AND name = :skill)}.
     * One such condition per skill means the job must have all of them. A subquery, not a join on the main
     * query: a join would repeat each job once per matching skill.
     */
    static Specification<JobPosting> hasSkill(String skillName) {
        return (job, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<JobPosting> sameJob = subquery.correlate(job);
            Join<JobPosting, Skill> skill = sameJob.join("skills");
            subquery.select(skill.get("id")).where(cb.equal(skill.get("name"), skillName));
            return cb.exists(subquery);
        };
    }

    static Specification<JobPosting> salaryAtLeast(BigDecimal yearly) {
        return (job, query, cb) -> cb.greaterThanOrEqualTo(job.get("salaryMaxPerYear"), yearly);
    }

    private static Specification<JobPosting> equal(String attribute, Object value) {
        return (job, query, cb) -> cb.equal(job.get(attribute), value);
    }

    static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
