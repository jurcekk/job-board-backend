package com.jobboard.company;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public company pages. */
@SecurityRequirements // public: no token needed (see OpenApiConfig)
@RestController
@RequestMapping("/api/v1/companies")
public class CompanyPageController {

    private final CompanyService companyService;

    public CompanyPageController(CompanyService companyService) {
        this.companyService = companyService;
    }

    /**
     * GET /companies/me is handled by CompanyController: when two mappings fit, Spring picks the one with
     * a fixed path over the one with a {variable}.
     */
    @GetMapping("/{id}")
    public CompanyPageResponse page(@PathVariable Long id) {
        return companyService.getPage(id);
    }
}
