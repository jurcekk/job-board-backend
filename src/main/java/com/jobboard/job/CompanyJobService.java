package com.jobboard.job;

import com.jobboard.common.Text;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.ConflictException;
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
import java.util.Map;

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
    private final ApplicantCounter applicantCounter;

    public CompanyJobService(JobPostingRepository jobs, CompanyRepository companies, CategoryRepository categories,
                             SkillService skillService, Clock clock, ApplicantCounter applicantCounter) {
        this.jobs = jobs;
        this.companies = companies;
        this.categories = categories;
        this.skillService = skillService;
        this.clock = clock;
        this.applicantCounter = applicantCounter;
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

    /**
     * DRAFT or CLOSED → PUBLISHED. The company must have filled in its country and description (job seekers
     * look at them), and the expiration date must still be in the allowed window: a draft may have waited
     * a long time.
     */
    @Transactional
    public JobPostingResponse publish(Long companyId, Long jobId) {
        JobPosting job = findOwn(companyId, jobId);
        Company company = job.getCompany();
        if (company.getCountry() == null || company.getDescription() == null) {
            throw new ConflictException(
                    "Add your company's country and description to its profile before publishing a job.");
        }
        if (!allowedExpirationDate(job.getExpirationDate())) {
            throw new ConflictException("Change the expiration date first. " + expirationDateRule());
        }
        job.publish(clock.instant());
        return JobPostingResponse.of(job);
    }

    /** PUBLISHED → CLOSED: no longer shown, no new applications. Publishing it again reopens it. */
    @Transactional
    public JobPostingResponse close(Long companyId, Long jobId) {
        JobPosting job = findOwn(companyId, jobId);
        job.close(clock.instant());
        return JobPostingResponse.of(job);
    }

    /**
     * A soft delete: the row stays (applications will point to it) but the job is gone for everyone,
     * its company included. Allowed in every state.
     */
    @Transactional
    public void delete(Long companyId, Long jobId) {
        findOwn(companyId, jobId).delete(clock.instant());
    }

    /** All the company's jobs, in every state except deleted, newest first. */
    @Transactional(readOnly = true)
    public List<OwnJobSummary> listOwn(Long companyId) {
        List<JobPosting> own = jobs.findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(companyId);
        Map<Long, ApplicantCount> counts = applicantCounter.countByJob(own.stream().map(JobPosting::getId).toList());
        return own.stream()
                .map(job -> OwnJobSummary.of(job, counts.getOrDefault(job.getId(), ApplicantCount.NONE)))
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

    private void checkExpirationDate(LocalDate date) {
        if (!allowedExpirationDate(date)) {
            throw new BadRequestException(expirationDateRule());
        }
    }

    /**
     * Tomorrow at the earliest, 60 days ahead at the latest. "Today" comes from the market clock
     * (Brussels time), not from this computer's time zone.
     */
    private boolean allowedExpirationDate(LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        return date.isAfter(today) && !date.isAfter(today.plusDays(MAX_DAYS_AHEAD));
    }

    private String expirationDateRule() {
        LocalDate today = LocalDate.now(clock);
        return "The expiration date must be between " + today.plusDays(1) + " (tomorrow) and "
                + today.plusDays(MAX_DAYS_AHEAD) + " (" + MAX_DAYS_AHEAD + " days from today).";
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
