package com.jobboard.company;

import com.jobboard.reference.ReferenceItem;

/**
 * The logged-in company's own profile. The industry comes with its name, so the client needn't look it up.
 * logoUrl is the public address of the logo, or null when there is none.
 */
public record CompanyProfileResponse(Long id, String email, String name, String description, String websiteUrl,
                                     ReferenceItem industry, CompanySize companySize, String city, String country,
                                     String logoUrl) {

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
                company.getCountry(),
                logoUrl(company));
    }

    static String logoUrl(Company company) {
        return company.getLogo() == null ? null : "/api/v1/companies/" + company.getAccountId() + "/logo";
    }
}
