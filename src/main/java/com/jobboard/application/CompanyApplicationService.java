package com.jobboard.application;

import com.jobboard.common.error.NotFoundException;
import com.jobboard.file.FileDownload;
import com.jobboard.file.FileService;
import com.jobboard.job.JobPostingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/** A company reviewing the applications to its own jobs. */
@Service
public class CompanyApplicationService {

    private final JobApplicationRepository applications;
    private final JobPostingRepository jobs;
    private final FileService files;
    private final Clock clock;

    public CompanyApplicationService(JobApplicationRepository applications, JobPostingRepository jobs,
                                     FileService files, Clock clock) {
        this.applications = applications;
        this.jobs = jobs;
        this.files = files;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ApplicantSummary> listForJob(Long companyId, Long jobId) {
        if (jobs.findByIdAndCompanyAccountIdAndDeletedAtIsNull(jobId, companyId).isEmpty()) {
            throw new NotFoundException("Job not found.");
        }
        return applications.findActiveByJob(jobId).stream().map(ApplicantSummary::of).toList();
    }

    /**
     * Opening an application marks it REVIEWED the first time, so the applicant knows it was seen. A GET
     * that changes something is unusual: it's still safe to repeat (only the first call has an effect).
     */
    @Transactional
    public ApplicationDetails open(Long companyId, Long applicationId) {
        JobApplication application = findForCompany(companyId, applicationId);
        application.markReviewed(clock.instant());
        return ApplicationDetails.of(application);
    }

    @Transactional
    public ApplicationDetails decide(Long companyId, Long applicationId, ApplicationStatusRequest request) {
        JobApplication application = findForCompany(companyId, applicationId);
        application.decide(request.status(), clock.instant());
        return ApplicationDetails.of(application);
    }

    /**
     * The CV sent with an application, for the applicant or the company that received it. Account ids
     * are unique across users and companies, so trying both queries can't mix them up.
     */
    @Transactional(readOnly = true)
    public FileDownload downloadCv(Long accountId, Long applicationId) {
        JobApplication application = applications.findByIdAndUserAccountId(applicationId, accountId)
                .or(() -> applications.findForCompany(applicationId, accountId))
                .orElseThrow(() -> new NotFoundException("Application not found."));
        return files.download(application.getCv());
    }

    private JobApplication findForCompany(Long companyId, Long applicationId) {
        return applications.findForCompany(applicationId, companyId)
                .orElseThrow(() -> new NotFoundException("Application not found."));
    }
}
