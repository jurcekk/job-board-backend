package com.jobboard.job;

import com.jobboard.common.Like;
import com.jobboard.common.PageResponse;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    /**
     * GET /companies: companies that are hiring, the most open jobs first. Two queries per page: the counts,
     * then the companies (with their industries, in the same query).
     */
    @Transactional(readOnly = true)
    public PageResponse<HiringCompany> hiringCompanies(CompanySearchRequest request) {
        String pattern = request.q() == null || request.q().isBlank() ? "%" : Like.contains(request.q().strip());
        Pageable pageable = PageRequest.of(request.page() == null ? 0 : request.page(),
                request.size() == null ? CompanySearchRequest.DEFAULT_SIZE : request.size());
        Page<JobPostingRepository.CompanyJobCount> counts =
                jobs.countPublicByCompany(LocalDate.now(clock), pattern, pageable);
        Map<Long, Company> byId = companies.findAllWithIndustryByAccountIdIn(
                        counts.getContent().stream().map(JobPostingRepository.CompanyJobCount::getCompanyId).toList())
                .stream().collect(Collectors.toMap(Company::getAccountId, Function.identity()));
        return PageResponse.of(counts, row -> HiringCompany.of(byId.get(row.getCompanyId()), row.getOpenJobs()));
    }

    /** GET /jobs: every filter optional, all combined; newest first unless sorted by salary. */
    @Transactional(readOnly = true)
    public PageResponse<JobSummary> search(JobSearchRequest filters) {
        if (filters.minSalary() != null && filters.salaryPeriod() == null) {
            throw new BadRequestException("Send salaryPeriod (HOUR, MONTH or YEAR) together with minSalary.");
        }
        Pageable pageable = PageRequest.of(
                filters.page() == null ? 0 : filters.page(),
                filters.size() == null ? JobSearchRequest.DEFAULT_SIZE : filters.size(),
                (filters.sort() == null ? JobSort.NEWEST : filters.sort()).sort());
        Page<JobPosting> page = jobs.findAll(JobSpecs.matching(filters, LocalDate.now(clock)), pageable);
        return PageResponse.of(page, JobSummary::of);
    }

    @Transactional(readOnly = true)
    public List<JobSummary> listByCompany(Long companyId) {
        if (!companies.existsByAccountIdAndDeletedAtIsNull(companyId)) {
            throw new NotFoundException("Company not found.");
        }
        return jobs.findPublicByCompany(companyId, LocalDate.now(clock)).stream()
                .map(JobSummary::of)
                .toList();
    }
}
