package com.jobboard.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * JpaSpecificationExecutor adds findAll(Specification, Pageable): queries put together at runtime from
 * small pieces (see JobSpecs), for searches where any combination of filters can be used.
 */
public interface JobPostingRepository extends JpaRepository<JobPosting, Long>, JpaSpecificationExecutor<JobPosting> {

    /**
     * The search. Overridden only to add the @EntityGraph: it tells Hibernate to load each job's company
     * and category in the same SELECT (a JOIN), instead of one extra SELECT per job when JobSummary reads
     * them (the "N+1 problem"). Safe with paging because each job has exactly one company and one
     * category, so the join doesn't multiply rows.
     */
    @Override
    @EntityGraph(attributePaths = {"company", "category"})
    Page<JobPosting> findAll(Specification<JobPosting> spec, Pageable pageable);

    /**
     * A job everyone may see: published, not deleted, not expired. Written in JPQL, which talks about
     * entities and their fields (JobPosting, j.expirationDate), not tables and columns. A derived name
     * for this query would be 90 characters long.
     */
    @Query("""
            select j from JobPosting j
            where j.id = :id
              and j.status = com.jobboard.job.JobStatus.PUBLISHED
              and j.deletedAt is null
              and j.expirationDate >= :today
            """)
    Optional<JobPosting> findPublic(@Param("id") Long id, @Param("today") LocalDate today);

    /** One row of {@link #countPublicByCompany}. */
    interface CompanyJobCount {
        Long getCompanyId();

        Long getOpenJobs();
    }

    /**
     * Companies with public jobs, the most open jobs first, with how many each has. Only ids and counts:
     * the companies themselves are loaded afterwards, for just this page. A Page needs the total too, which
     * countQuery gives. {@code pattern} is a LIKE pattern from Like.contains(), or "%" for every company.
     */
    @Query(value = """
            select j.company.accountId as companyId, count(j) as openJobs from JobPosting j
            where j.status = com.jobboard.job.JobStatus.PUBLISHED
              and j.deletedAt is null
              and j.expirationDate >= :today
              and j.company.deletedAt is null
              and j.company.name like :pattern escape '!'
            group by j.company.accountId, j.company.name
            order by count(j) desc, j.company.name asc, j.company.accountId asc
            """, countQuery = """
            select count(distinct j.company.accountId) from JobPosting j
            where j.status = com.jobboard.job.JobStatus.PUBLISHED
              and j.deletedAt is null
              and j.expirationDate >= :today
              and j.company.deletedAt is null
              and j.company.name like :pattern escape '!'
            """)
    Page<CompanyJobCount> countPublicByCompany(@Param("today") LocalDate today, @Param("pattern") String pattern,
                                               Pageable pageable);

    /** A company's public jobs, most recently published first. */
    @EntityGraph(attributePaths = {"company", "category"})
    @Query("""
            select j from JobPosting j
            where j.company.accountId = :companyId
              and j.status = com.jobboard.job.JobStatus.PUBLISHED
              and j.deletedAt is null
              and j.expirationDate >= :today
            order by j.publishedAt desc, j.id desc
            """)
    List<JobPosting> findPublicByCompany(@Param("companyId") Long companyId, @Param("today") LocalDate today);

    /** The company's own job. Another company's job, or a deleted one, isn't found: 404. */
    Optional<JobPosting> findByIdAndCompanyAccountIdAndDeletedAtIsNull(Long id, Long companyId);

    @EntityGraph(attributePaths = {"company", "category"})
    List<JobPosting> findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long companyId);
}
