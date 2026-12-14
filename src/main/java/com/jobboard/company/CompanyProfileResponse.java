package com.jobboard.company;

import com.jobboard.reference.ReferenceItem;

/** The logged-in company's own profile. The industry comes with its name, so the client needn't look it up. */
public record CompanyProfileResponse(Long id, String email, String name, String description, String websiteUrl,
                                     ReferenceItem industry, CompanySize companySize, String city, String country) {

    static CompanyProfileResponse from(Company company) {
        return new CompanyProfileResponse(
                company.getAccountId(),
                company.getAccount().getEmail(),
                company.getName(),
                company.getDescription(),
                company.getWebsiteUrl(),
                company.getIndustry() == null ? null : ReferenceItem.of(company.getIndustry()),
                company.getCompanySize(),
                company.getCity(),
                company.getCountry());
    }
}
