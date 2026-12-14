package com.jobboard.job;

import com.jobboard.common.error.ConflictException;
import com.jobboard.company.Company;
import com.jobboard.reference.Category;
import com.jobboard.reference.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * A job a company offers. Maps to {@code job_postings}. Its status follows the small state machine
 * described in {@link JobStatus}; the methods below are the only way to move between states, so a job
 * can't end up in a state the rules don't allow.
 */
@Entity
@Table(name = "job_postings")
public class JobPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    private String title;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    private WorkMode workMode;

    @Enumerated(EnumType.STRING)
    private EmploymentType employmentType;

    @Enumerated(EnumType.STRING)
    private ExperienceLevel experienceLevel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private Category category;

    @Embedded
    private Salary salary;

    /**
     * Computed by MySQL from the salary (see V8), so salaries per hour, month and year can be compared.
     * Read-only for Hibernate: never sent in INSERT or UPDATE. Only used in search queries.
     */
    @Column(insertable = false, updatable = false)
    private BigDecimal salaryMaxPerYear;

    private String city;

    private String country;

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private LocalDate expirationDate;

    /** When it was first published; null while it's a draft. */
    private Instant publishedAt;

    /** Set instead of deleting the row ("soft delete"); null while the job exists. */
    private Instant deletedAt;

    private Instant createdAt;

    private Instant updatedAt;

    @ManyToMany
    @JoinTable(name = "job_posting_skills",
            joinColumns = @JoinColumn(name = "job_posting_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    private Set<Skill> skills = new HashSet<>();

    protected JobPosting() {
    }

    /** Every new job starts as a DRAFT: only its company can see it. */
    public JobPosting(Company company, JobDetails details, Instant now) {
        this.company = company;
        this.status = JobStatus.DRAFT;
        this.createdAt = now;
        update(details, now);
    }

    /** Replaces every editable field: PUT sends the whole job. Allowed in every state. */
    public void update(JobDetails details, Instant now) {
        this.title = details.title();
        this.description = details.description();
        this.workMode = details.workMode();
        this.employmentType = details.employmentType();
        this.experienceLevel = details.experienceLevel();
        this.category = details.category();
        this.salary = details.salary();
        this.city = details.city();
        this.country = details.country();
        this.expirationDate = details.expirationDate();
        this.skills.clear();
        this.skills.addAll(details.skills());
        // Set by hand rather than with @PreUpdate: changing only the skills changes another table, and
        // @PreUpdate wouldn't run.
        this.updatedAt = now;
    }

    public void publish(Instant now) {
        if (status == JobStatus.PUBLISHED) {
            throw new ConflictException("This job is already published.");
        }
        status = JobStatus.PUBLISHED;
        if (publishedAt == null) {
            publishedAt = now; // reopening a closed job keeps its first date
        }
        updatedAt = now;
    }

    public void close(Instant now) {
        if (status != JobStatus.PUBLISHED) {
            throw new ConflictException("Only a published job can be closed.");
        }
        status = JobStatus.CLOSED;
        updatedAt = now;
    }

    public void delete(Instant now) {
        deletedAt = now;
        updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public WorkMode getWorkMode() {
        return workMode;
    }

    public EmploymentType getEmploymentType() {
        return employmentType;
    }

    public ExperienceLevel getExperienceLevel() {
        return experienceLevel;
    }

    public Category getCategory() {
        return category;
    }

    public Salary getSalary() {
        return salary;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }

    public JobStatus getStatus() {
        return status;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Set<Skill> getSkills() {
        return Collections.unmodifiableSet(skills);
    }

    /** The editable fields, already checked and converted (category and skills loaded from the database). */
    public record JobDetails(String title, String description, WorkMode workMode, EmploymentType employmentType,
                             ExperienceLevel experienceLevel, Category category, Collection<Skill> skills,
                             Salary salary, String city, String country, LocalDate expirationDate) {
    }
}
