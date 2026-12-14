package com.jobboard.company;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Only accounts with the COMPANY role get here: see the rules in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/companies/me")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    /** The caller's own company: the account id comes from the token's "sub" claim. */
    @GetMapping
    public CompanyProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return companyService.getProfile(Long.valueOf(jwt.getSubject()));
    }
}
