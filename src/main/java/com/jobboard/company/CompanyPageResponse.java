package com.jobboard.company;

import com.jobboard.reference.ReferenceItem;

/** A company's public page. Unlike the company's own profile, it has no email address. */
public record CompanyPageResponse(Long id, String name, String description, String websiteUrl,
                                  ReferenceItem industry, CompanySize companySize, String city, String country,
                                  String logoUrl) {

    static CompanyPageResponse of(Company company) {
        return new CompanyPageResponse(
                company.getAccountId(),
                company.getName(),
                company.getDescription(),
                company.getWebsiteUrl(),
                company.getIndustry() == null ? null : ReferenceItem.of(company.getIndustry()),
                company.getCompanySize(),
                company.getCity(),
                company.getCountry(),
                CompanySummary.logoUrl(company));
    }
}
