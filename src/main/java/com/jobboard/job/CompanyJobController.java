package com.jobboard.job;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A company managing its own jobs (COMPANY accounts only; see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
public class CompanyJobController {

    private final CompanyJobService jobService;

    public CompanyJobController(CompanyJobService jobService) {
        this.jobService = jobService;
    }

    /** Creates a DRAFT, visible only to the company until it's published. */
    @PostMapping("/jobs")
    @ResponseStatus(HttpStatus.CREATED)
    public JobPostingResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody JobPostingRequest request) {
        return jobService.create(companyId(jwt), request);
    }

    @PutMapping("/jobs/{id}")
    public JobPostingResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                     @Valid @RequestBody JobPostingRequest request) {
        return jobService.update(companyId(jwt), id, request);
    }

    @PostMapping("/jobs/{id}/publish")
    public JobPostingResponse publish(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return jobService.publish(companyId(jwt), id);
    }

    @PostMapping("/jobs/{id}/close")
    public JobPostingResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return jobService.close(companyId(jwt), id);
    }

    @DeleteMapping("/jobs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        jobService.delete(companyId(jwt), id);
    }

    /** The company's jobs, newest first, each with its applicant counts. */
    @GetMapping("/companies/me/jobs")
    public List<OwnJobSummary> listOwn(@AuthenticationPrincipal Jwt jwt) {
        return jobService.listOwn(companyId(jwt));
    }

    private static Long companyId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
