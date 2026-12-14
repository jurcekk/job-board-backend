package com.jobboard.savedjob;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** The id type is the composite key: findById(new SavedJobId(userId, jobId)). */
public interface SavedJobRepository extends JpaRepository<SavedJob, SavedJobId> {

    /** "id.userId": a field inside the key. Deleted jobs are left out; closed and expired ones stay. */
    @EntityGraph(attributePaths = {"job", "job.company", "job.category"})
    List<SavedJob> findAllByIdUserIdAndJobDeletedAtIsNullOrderBySavedAtDesc(Long userId);
}
