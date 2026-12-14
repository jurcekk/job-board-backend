package com.jobboard.application;

import com.jobboard.common.Text;
import com.jobboard.common.error.ConflictException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.file.StoredFile;
import com.jobboard.job.JobPosting;
import com.jobboard.job.JobPostingRepository;
import com.jobboard.user.User;
import com.jobboard.user.UserCvService;
import com.jobboard.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What a job seeker does with applications. */
@Service
public class UserApplicationService {

    private final JobApplicationRepository applications;
    private final JobPostingRepository jobs;
    private final UserRepository users;
    private final UserCvService cvService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public UserApplicationService(JobApplicationRepository applications, JobPostingRepository jobs,
                                  UserRepository users, UserCvService cvService, ApplicationEventPublisher events,
                                  Clock clock) {
        this.applications = applications;
        this.jobs = jobs;
        this.users = users;
        this.cvService = cvService;
        this.events = events;
        this.clock = clock;
    }

    /**
     * The job must be public (published, not expired, not deleted) and the user must have a CV. One
     * application per job: a second one is 409, unless the first was withdrawn, then it's sent again.
     * Two requests at the same moment can both pass the check; the database's UNIQUE constraint stops
     * the second, and GlobalExceptionHandler turns that into 409 as well.
     */
    @Transactional
    public MyApplicationResponse apply(Long userId, Long jobId, ApplyRequest request) {
        JobPosting job = jobs.findPublic(jobId, LocalDate.now(clock))
                .orElseThrow(() -> new NotFoundException("Job not found."));
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("This user no longer exists."));
        StoredFile cv = user.getCv();
        if (cv == null) {
            throw new ConflictException("Upload your CV before applying.");
        }
        String coverLetter = request == null ? null : Text.trimToNull(request.coverLetter());
        Instant now = clock.instant();

        JobApplication application = applications.findByJobIdAndUserAccountId(jobId, userId).orElse(null);
        if (application == null) {
            application = applications.save(new JobApplication(job, user, cv, coverLetter, now));
        } else {
            StoredFile previousCv = application.getCv();
            application.reapply(cv, coverLetter, now);
            if (previousCv != cv) {
                // The old application's CV may now be used by nothing at all.
                cvService.deleteIfUnused(previousCv);
            }
        }
        // Whoever cares can react, inside this transaction (talent invitations become APPLIED). An event
        // keeps this package from depending on theirs.
        events.publishEvent(new ApplicationSubmitted(jobId, userId, now));
        return MyApplicationResponse.of(application);
    }

    /** Every application the user ever sent, withdrawn ones too, newest first. */
    @Transactional(readOnly = true)
    public List<MyApplicationResponse> listMine(Long userId) {
        return applications.findAllByUserAccountIdOrderByAppliedAtDescIdDesc(userId).stream()
                .map(MyApplicationResponse::of)
                .toList();
    }

    @Transactional
    public MyApplicationResponse withdraw(Long userId, Long applicationId) {
        JobApplication application = applications.findByIdAndUserAccountId(applicationId, userId)
                .orElseThrow(() -> new NotFoundException("Application not found."));
        application.withdraw(clock.instant());
        return MyApplicationResponse.of(application);
    }
}
