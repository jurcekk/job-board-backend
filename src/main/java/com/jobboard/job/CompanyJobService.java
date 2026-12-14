package com.jobboard.job;

import com.jobboard.common.Text;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.job.JobPosting.JobDetails;
import com.jobboard.reference.Category;
import com.jobboard.reference.CategoryRepository;
import com.jobboard.reference.SkillService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** What a company does with its own jobs. Every method takes the company's id from its token. */
@Service
public class CompanyJobService {

    /** The latest expiration date allowed, counted from today. */
    static final int MAX_DAYS_AHEAD = 60;

    private final JobPostingRepository jobs;
    private final CompanyRepository companies;
    private final CategoryRepository categories;
    private final SkillService skillService;
    private final Clock clock;

    public CompanyJobService(JobPostingRepository jobs, CompanyRepository companies, CategoryRepository categories,
                             SkillService skillService, Clock clock) {
        this.jobs = jobs;
        this.companies = companies;
        this.categories = categories;
        this.skillService = skillService;
        this.clock = clock;
    }

    @Transactional
    public JobPostingResponse create(Long companyId, JobPostingRequest request) {
        Company company = companies.findById(companyId)
                .orElseThrow(() -> new NotFoundException("This company no longer exists."));
        JobDetails details = details(request);
        checkExpirationDate(details.expirationDate());
        JobPosting job = jobs.save(new JobPosting(company, details, clock.instant()));
        return JobPostingResponse.of(job);
    }

    /**
     * The expiration date is only checked when it changes, so fixing a typo in a job that expires today
     * (or already has) doesn't force a new date.
     */
    @Transactional
    public JobPostingResponse update(Long companyId, Long jobId, JobPostingRequest request) {
        JobPosting job = findOwn(companyId, jobId);
        JobDetails details = details(request);
        if (!details.expirationDate().equals(job.getExpirationDate())) {
            checkExpirationDate(details.expirationDate());
        }
        job.update(details, clock.instant());
        return JobPostingResponse.of(job);
    }

    /** All the company's jobs, in every state except deleted, newest first. */
    @Transactional(readOnly = true)
    public List<JobSummary> listOwn(Long companyId) {
        return jobs.findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(companyId).stream()
                .map(JobSummary::of)
                .toList();
    }

    private JobPosting findOwn(Long companyId, Long jobId) {
        return jobs.findByIdAndCompanyAccountIdAndDeletedAtIsNull(jobId, companyId)
                .orElseThrow(() -> new NotFoundException("Job not found."));
    }

    /** Turns the request into checked values: trimmed text, upper-case country, loaded category and skills. */
    private JobDetails details(JobPostingRequest request) {
        SalaryRequest salary = request.salary();
        return new JobDetails(
                request.title().strip(),
                request.description(),
                request.workMode(),
                request.employmentType(),
                request.experienceLevel(),
                category(request.categoryId()),
                skillService.findOrCreate(request.skills() == null ? List.of() : request.skills()),
                new Salary(money(salary.min()), money(salary.max()), salary.currency(), salary.period()),
                Text.trimToNull(request.city()),
                Text.countryCode(request.country()),
                request.expirationDate());
    }

    /**
     * Tomorrow at the earliest, 60 days ahead at the latest. "Today" comes from the market clock
     * (Brussels time), not from this computer's time zone.
     */
    void checkExpirationDate(LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        LocalDate earliest = today.plusDays(1);
        LocalDate latest = today.plusDays(MAX_DAYS_AHEAD);
        if (date.isBefore(earliest) || date.isAfter(latest)) {
            throw new BadRequestException("The expiration date must be between " + earliest + " (tomorrow) and "
                    + latest + " (" + MAX_DAYS_AHEAD + " days from today).");
        }
    }

    private Category category(Long categoryId) {
        return categories.findById(categoryId)
                .orElseThrow(() -> new BadRequestException("Unknown category: " + categoryId + "."));
    }

    /** 3000 → 3000.00, as the database stores it, so a new job's response looks like a later GET. */
    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY); // @Digits already allows at most 2 decimals
    }
}
