package com.jobboard.company;

import com.jobboard.common.Text;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.reference.Industry;
import com.jobboard.reference.IndustryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private final CompanyRepository companies;
    private final IndustryRepository industries;

    public CompanyService(CompanyRepository companies, IndustryRepository industries) {
        this.companies = companies;
        this.industries = industries;
    }

    /** Built inside the transaction, because the account and industry are loaded lazily (see UserService). */
    @Transactional(readOnly = true)
    public CompanyProfileResponse getProfile(Long accountId) {
        return CompanyProfileResponse.from(find(accountId));
    }

    /** Public: anyone can look at any company. */
    @Transactional(readOnly = true)
    public CompanyPageResponse getPage(Long companyId) {
        return CompanyPageResponse.of(companies.findByAccountIdAndDeletedAtIsNull(companyId)
                .orElseThrow(() -> new NotFoundException("Company not found.")));
    }

    @Transactional
    public CompanyProfileResponse updateProfile(Long accountId, UpdateCompanyProfileRequest request) {
        Company company = find(accountId);
        company.updateProfile(
                request.name().strip(),
                Text.trimToNull(request.description()),
                Text.trimToNull(request.websiteUrl()),
                industry(request.industryId()),
                request.companySize(),
                Text.trimToNull(request.city()),
                Text.countryCode(request.country()));
        return CompanyProfileResponse.from(company);
    }

    private Industry industry(Long industryId) {
        if (industryId == null) {
            return null;
        }
        return industries.findById(industryId)
                .orElseThrow(() -> new BadRequestException("Unknown industry: " + industryId + "."));
    }

    private Company find(Long accountId) {
        return companies.findById(accountId)
                .orElseThrow(() -> new NotFoundException("This company no longer exists."));
    }
}
