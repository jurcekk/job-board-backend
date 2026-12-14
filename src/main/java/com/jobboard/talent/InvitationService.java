package com.jobboard.talent;

import com.jobboard.application.ApplicationStatus;
import com.jobboard.application.ApplicationSubmitted;
import com.jobboard.application.JobApplication;
import com.jobboard.application.JobApplicationRepository;
import com.jobboard.common.MarketTime;
import com.jobboard.common.Text;
import com.jobboard.common.error.ConflictException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.common.error.TooManyRequestsException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.job.JobPosting;
import com.jobboard.job.JobPostingRepository;
import com.jobboard.user.User;
import com.jobboard.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class InvitationService {

    /** Per company and calendar day (Brussels time). */
    static final int DAILY_LIMIT = 20;

    private final TalentInvitationRepository invitations;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final JobPostingRepository jobs;
    private final JobApplicationRepository applications;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public InvitationService(TalentInvitationRepository invitations, CompanyRepository companies,
                             UserRepository users, JobPostingRepository jobs, JobApplicationRepository applications,
                             ApplicationEventPublisher events, Clock clock) {
        this.invitations = invitations;
        this.companies = companies;
        this.users = users;
        this.jobs = jobs;
        this.applications = applications;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Invites a public candidate to one of the company's public jobs: once per job and candidate, at most
     * 20 a day. The company's row is locked first, so two invitations sent at the same moment are
     * counted one after the other and can't both be the 20th.
     */
    @Transactional
    public SentInvitationResponse invite(Long companyId, UUID publicId, InviteRequest request) {
        Company company = companies.findByIdForUpdate(companyId)
                .orElseThrow(() -> new NotFoundException("This company no longer exists."));
        User candidate = users.findByPublicIdAndProfilePublicTrue(publicId)
                .orElseThrow(() -> new NotFoundException("Profile not found."));
        LocalDate today = LocalDate.now(clock);
        JobPosting job = jobs.findPublic(request.jobId(), today)
                .filter(found -> found.getCompany().getAccountId().equals(companyId))
                .orElseThrow(() -> new NotFoundException("Job not found among your public jobs."));
        if (invitations.existsByJobIdAndUserAccountId(job.getId(), candidate.getAccountId())) {
            throw new ConflictException("This candidate has already been invited to this job.");
        }
        Instant startOfToday = today.atStartOfDay(MarketTime.ZONE).toInstant();
        if (invitations.countSentSince(companyId, startOfToday) >= DAILY_LIMIT) {
            throw new TooManyRequestsException(
                    "You can send at most " + DAILY_LIMIT + " invitations a day. Try again tomorrow.");
        }

        TalentInvitation invitation = invitations.save(
                new TalentInvitation(job, candidate, Text.trimToNull(request.message()), clock.instant()));
        events.publishEvent(new InvitationSent(candidate.getAccountId(), candidate.getAccount().getEmail(),
                company.getName(), job.getId(), job.getTitle(), invitation.getMessage()));
        return SentInvitationResponse.of(invitation, null);
    }

    @Transactional(readOnly = true)
    public List<SentInvitationResponse> listSent(Long companyId) {
        return invitations.findAllByJobCompanyAccountIdAndJobDeletedAtIsNullOrderByCreatedAtDescIdDesc(companyId)
                .stream()
                .map(invitation -> SentInvitationResponse.of(invitation, applicationId(invitation)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MyInvitationResponse> listMine(Long userId) {
        return invitations.findAllByUserAccountIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(MyInvitationResponse::of)
                .toList();
    }

    @Transactional
    public MyInvitationResponse decline(Long userId, Long invitationId) {
        TalentInvitation invitation = invitations.findByIdAndUserAccountId(invitationId, userId)
                .orElseThrow(() -> new NotFoundException("Invitation not found."));
        invitation.decline(clock.instant());
        return MyInvitationResponse.of(invitation);
    }

    /**
     * Applying to a job answers the invitation to it. @EventListener (not @TransactionalEventListener)
     * runs right away, inside the applying transaction: the application and this change are saved
     * together, or not at all.
     */
    @EventListener
    public void onApplicationSubmitted(ApplicationSubmitted event) {
        invitations.findByJobIdAndUserAccountId(event.jobId(), event.userId())
                .ifPresent(invitation -> invitation.markApplied(event.at()));
    }

    /** Once the candidate applied, the company may follow the link to the application (and their name). */
    private Long applicationId(TalentInvitation invitation) {
        if (invitation.getStatus() != InvitationStatus.APPLIED) {
            return null;
        }
        return applications.findByJobIdAndUserAccountId(invitation.getJob().getId(), invitation.getUser().getAccountId())
                .filter(application -> application.getStatus() != ApplicationStatus.WITHDRAWN)
                .map(JobApplication::getId)
                .orElse(null);
    }
}
