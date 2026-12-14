package com.jobboard.company;

/** The logged-in company's own profile. More fields (description, country, ...) come in M2. */
public record CompanyProfileResponse(Long id, String email, String name) {

    static CompanyProfileResponse from(Company company) {
        return new CompanyProfileResponse(company.getAccountId(), company.getAccount().getEmail(), company.getName());
    }
}
