package com.jobboard.job;

import com.jobboard.company.Company;
import com.jobboard.company.CompanySummary;
import com.jobboard.reference.ReferenceItem;

/** A row of the public company list: a company with open jobs, and how many. */
public record HiringCompany(Long id, String name, String logoUrl, ReferenceItem industry, String city,
                            String country, long openJobs) {

    static HiringCompany of(Company company, long openJobs) {
        return new HiringCompany(
                company.getAccountId(),
                company.getName(),
                CompanySummary.logoUrl(company),
                company.getIndustry() == null ? null : ReferenceItem.of(company.getIndustry()),
                company.getCity(),
                company.getCountry(),
                openJobs);
    }
}
