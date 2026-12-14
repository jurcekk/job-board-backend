package com.jobboard.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * One job in a user's work history. The "many" side of one-to-many: each row knows its user.
 * <p>
 * User has no List of experiences on purpose. The rows are always read through the repository with an
 * explicit query ("this user's, newest first"), which is easier to follow than a collection Hibernate
 * loads in the background, and a User can be loaded without dragging its whole history along.
 */
@Entity
@Table(name = "work_experiences")
public class WorkExperience {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private String jobTitle;

    private String companyName;

    /** LocalDate: a date without a time or time zone, stored in a DATE column. */
    private LocalDate startDate;

    /** null while the user still works there. */
    private LocalDate endDate;

    @Column(columnDefinition = "TEXT")
    private String description;

    protected WorkExperience() {
    }

    public WorkExperience(User user) {
        this.user = user;
    }

    public void update(String jobTitle, String companyName, LocalDate startDate, LocalDate endDate,
                       String description) {
        this.jobTitle = jobTitle;
        this.companyName = companyName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public String getCompanyName() {
        return companyName;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public String getDescription() {
        return description;
    }
}
