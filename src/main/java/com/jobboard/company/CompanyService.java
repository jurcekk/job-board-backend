package com.jobboard.company;

import com.jobboard.common.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private final CompanyRepository companies;

    public CompanyService(CompanyRepository companies) {
        this.companies = companies;
    }

    /** Built inside the transaction, because company.getAccount() is loaded lazily (see UserService). */
    @Transactional(readOnly = true)
    public CompanyProfileResponse getProfile(Long accountId) {
        return companies.findById(accountId)
                .map(CompanyProfileResponse::from)
                .orElseThrow(() -> new NotFoundException("This company no longer exists."));
    }
}
