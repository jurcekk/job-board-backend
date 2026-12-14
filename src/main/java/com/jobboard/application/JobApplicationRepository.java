package com.jobboard.application;

import com.jobboard.file.StoredFile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    Optional<JobApplication> findByJobIdAndUserAccountId(Long jobId, Long userId);

    /** The user's own application; someone else's isn't found (404). */
    Optional<JobApplication> findByIdAndUserAccountId(Long id, Long userId);

    @EntityGraph(attributePaths = {"job", "job.company", "cv"})
    List<JobApplication> findAllByUserAccountIdOrderByAppliedAtDescIdDesc(Long userId);

    boolean existsByCv(StoredFile cv);

    /** One DELETE statement for all of a user's applications (see AccountDeletionService for why). */
    @Modifying
    @Query("delete from JobApplication a where a.user.accountId = :userId")
    void deleteAllOfUser(@Param("userId") Long userId);

    /**
     * An application as its company may see it: the job is the company's own and not deleted, and the
     * applicant hasn't withdrawn it (then it's the applicant's business only).
     */
    @Query("""
            select a from JobApplication a
            where a.id = :id
              and a.job.company.accountId = :companyId
              and a.job.deletedAt is null
              and a.status <> com.jobboard.application.ApplicationStatus.WITHDRAWN
            """)
    Optional<JobApplication> findForCompany(@Param("id") Long id, @Param("companyId") Long companyId);

    /** A job's applications for its company, newest first, with the applicants loaded in the same query. */
    @EntityGraph(attributePaths = {"user"})
    @Query("""
            select a from JobApplication a
            where a.job.id = :jobId
              and a.status <> com.jobboard.application.ApplicationStatus.WITHDRAWN
            order by a.appliedAt desc, a.id desc
            """)
    List<JobApplication> findActiveByJob(@Param("jobId") Long jobId);
}
