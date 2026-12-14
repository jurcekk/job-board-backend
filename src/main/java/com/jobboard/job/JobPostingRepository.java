package com.jobboard.job;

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

    /** A company's public jobs, most recently published first. */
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

    List<JobPosting> findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long companyId);
}
