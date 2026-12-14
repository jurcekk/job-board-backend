package com.jobboard.company;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in company's own profile. Only accounts with the COMPANY role get here (see SecurityConfig).
 * The account id comes from the token's "sub" claim, so "me" is always the caller.
 */
@RestController
@RequestMapping("/api/v1/companies/me")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    public CompanyProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return companyService.getProfile(accountId(jwt));
    }

    @PutMapping
    public CompanyProfileResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody UpdateCompanyProfileRequest request) {
        return companyService.updateProfile(accountId(jwt), request);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
