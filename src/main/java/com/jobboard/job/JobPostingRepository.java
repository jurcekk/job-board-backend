package com.jobboard.job;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    /** The company's own job. Another company's job, or a deleted one, isn't found: 404. */
    Optional<JobPosting> findByIdAndCompanyAccountIdAndDeletedAtIsNull(Long id, Long companyId);

    List<JobPosting> findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long companyId);
}
