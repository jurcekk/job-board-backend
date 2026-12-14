package com.jobboard.savedjob;

import com.jobboard.common.error.NotFoundException;
import com.jobboard.job.JobPostingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
public class SavedJobService {

    private final SavedJobRepository savedJobs;
    private final JobPostingRepository jobs;
    private final Clock clock;

    public SavedJobService(SavedJobRepository savedJobs, JobPostingRepository jobs, Clock clock) {
        this.savedJobs = savedJobs;
        this.jobs = jobs;
        this.clock = clock;
    }

    /** Only public jobs can be saved. Saving one twice changes nothing (PUT is idempotent). */
    @Transactional
    public void save(Long userId, Long jobId) {
        if (jobs.findPublic(jobId, LocalDate.now(clock)).isEmpty()) {
            throw new NotFoundException("Job not found.");
        }
        SavedJobId id = new SavedJobId(userId, jobId);
        if (!savedJobs.existsById(id)) {
            savedJobs.save(new SavedJob(id, clock.instant()));
        }
    }

    /** Removing a job that isn't on the list is fine too: the result is the same. */
    @Transactional
    public void remove(Long userId, Long jobId) {
        savedJobs.deleteById(new SavedJobId(userId, jobId));
    }

    @Transactional(readOnly = true)
    public List<SavedJobResponse> list(Long userId) {
        return savedJobs.findAllByIdUserIdAndJobDeletedAtIsNullOrderBySavedAtDesc(userId).stream()
                .map(SavedJobResponse::of)
                .toList();
    }
}
