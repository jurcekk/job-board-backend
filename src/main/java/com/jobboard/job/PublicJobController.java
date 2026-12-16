package com.jobboard.job;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import com.jobboard.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Public job pages: no token needed (see SecurityConfig). */
@SecurityRequirements // public: no token needed (see OpenApiConfig)
@RestController
@RequestMapping("/api/v1")
public class PublicJobController {

    private final PublicJobService jobService;

    public PublicJobController(PublicJobService jobService) {
        this.jobService = jobService;
    }

    /** Public job search. The filters arrive as query parameters, collected into one record. */
    @GetMapping("/jobs")
    public PageResponse<JobSummary> search(@Valid @ModelAttribute JobSearchRequest filters) {
        return jobService.search(filters);
    }

    /**
     * The token is optional here: without one, jwt is null. With a valid one, a company also sees its own
     * unpublished jobs. (A broken or expired token is still refused with 401, even on a public page.)
     */
    @GetMapping("/jobs/{id}")
    public JobPostingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return jobService.get(id, jwt == null ? null : Long.valueOf(jwt.getSubject()));
    }

    /** Companies with open jobs, the most first. Companies without any aren't listed. */
    @GetMapping("/companies")
    public PageResponse<HiringCompany> companies(@Valid @ModelAttribute CompanySearchRequest request) {
        return jobService.hiringCompanies(request);
    }

    @GetMapping("/companies/{id}/jobs")
    public List<JobSummary> companyJobs(@PathVariable Long id) {
        return jobService.listByCompany(id);
    }
}
