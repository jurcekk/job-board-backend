package com.jobboard.company;

import com.jobboard.auth.Account;
import com.jobboard.file.StoredFile;
import com.jobboard.reference.Industry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A company's profile. Maps to {@code companies}; one per COMPANY account.
 */
@Entity
@Table(name = "companies")
public class Company {

    @Id
    private Long accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String websiteUrl;

    /** Many companies share one industry: many-to-one, a plain foreign key (industry_id). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "industry_id")
    private Industry industry;

    @Enumerated(EnumType.STRING)
    private CompanySize companySize;

    private String city;

    /** ISO code of an EU country, e.g. "DE". */
    private String country;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "logo_file_id")
    private StoredFile logo;

    private Instant deletedAt;

    protected Company() {
    }

    public Company(Account account, String name) {
        this.account = account;
        this.name = name;
    }

    /** Replaces every editable field: PUT sends the whole profile. */
    public void updateProfile(String name, String description, String websiteUrl, Industry industry,
                              CompanySize companySize, String city, String country) {
        this.name = name;
        this.description = description;
        this.websiteUrl = websiteUrl;
        this.industry = industry;
        this.companySize = companySize;
        this.city = city;
        this.country = country;
    }

    /** Hides the company everywhere. Returns its logo, which the caller deletes (or null). */
    public StoredFile markDeleted(Instant now) {
        deletedAt = now;
        return replaceLogo(null);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Sets the new logo (or null to remove it) and returns the one it replaces, or null. */
    public StoredFile replaceLogo(StoredFile newLogo) {
        StoredFile old = logo;
        logo = newLogo;
        return old;
    }

    public StoredFile getLogo() {
        return logo;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public Industry getIndustry() {
        return industry;
    }

    public CompanySize getCompanySize() {
        return companySize;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }
}
