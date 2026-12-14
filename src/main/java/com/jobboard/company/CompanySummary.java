package com.jobboard.company;

/** The few company facts shown next to a job: who posted it, and their logo. */
public record CompanySummary(Long id, String name, String logoUrl) {

    public static CompanySummary of(Company company) {
        return new CompanySummary(company.getAccountId(), company.getName(), logoUrl(company));
    }

    /** The public address of the logo, or null when there is none. */
    public static String logoUrl(Company company) {
        return company.getLogo() == null ? null : "/api/v1/companies/" + company.getAccountId() + "/logo";
    }
}
