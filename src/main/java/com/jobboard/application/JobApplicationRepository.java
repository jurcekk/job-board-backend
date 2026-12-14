package com.jobboard.application;

import com.jobboard.file.StoredFile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    Optional<JobApplication> findByJobIdAndUserAccountId(Long jobId, Long userId);

    /** The user's own application; someone else's isn't found (404). */
    Optional<JobApplication> findByIdAndUserAccountId(Long id, Long userId);

    @EntityGraph(attributePaths = {"job", "job.company", "cv"})
    List<JobApplication> findAllByUserAccountIdOrderByAppliedAtDescIdDesc(Long userId);

    boolean existsByCv(StoredFile cv);
}
