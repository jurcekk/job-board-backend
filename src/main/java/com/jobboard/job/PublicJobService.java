package com.jobboard.job;

import com.jobboard.common.error.NotFoundException;
import com.jobboard.company.CompanyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Reading jobs from the outside: what anyone may see. */
@Service
public class PublicJobService {

    private final JobPostingRepository jobs;
    private final CompanyRepository companies;
    private final Clock clock;

    public PublicJobService(JobPostingRepository jobs, CompanyRepository companies, Clock clock) {
        this.jobs = jobs;
        this.companies = companies;
        this.clock = clock;
    }

    /**
     * A public job, or (for its own company) any of the company's jobs that isn't deleted: a company
     * previews its drafts at the same address the public will use. Everyone else gets 404, so nobody
     * learns that a draft exists.
     *
     * @param viewerAccountId the logged-in caller, or null for an anonymous visitor
     */
    @Transactional(readOnly = true)
    public JobPostingResponse get(Long jobId, Long viewerAccountId) {
        return jobs.findPublic(jobId, LocalDate.now(clock))
                .or(() -> viewerAccountId == null
                        ? Optional.empty()
                        : jobs.findByIdAndCompanyAccountIdAndDeletedAtIsNull(jobId, viewerAccountId))
                .map(JobPostingResponse::of)
                .orElseThrow(() -> new NotFoundException("Job not found."));
    }

    @Transactional(readOnly = true)
    public List<JobSummary> listByCompany(Long companyId) {
        if (!companies.existsById(companyId)) {
            throw new NotFoundException("Company not found.");
        }
        return jobs.findPublicByCompany(companyId, LocalDate.now(clock)).stream()
                .map(JobSummary::of)
                .toList();
    }
}
