package com.jobboard.application;

import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Companies reviewing applications (COMPANY only, except the CV download; see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
public class CompanyApplicationController {

    private final CompanyApplicationService applicationService;

    public CompanyApplicationController(CompanyApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping("/jobs/{jobId}/applications")
    public List<ApplicantSummary> listForJob(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId) {
        return applicationService.listForJob(accountId(jwt), jobId);
    }

    @GetMapping("/applications/{id}")
    public ApplicationDetails open(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return applicationService.open(accountId(jwt), id);
    }

    /** PATCH: changes one part of the application (its status), not the whole thing (that would be PUT). */
    @PatchMapping("/applications/{id}/status")
    public ApplicationDetails decide(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                     @Valid @RequestBody ApplicationStatusRequest request) {
        return applicationService.decide(accountId(jwt), id, request);
    }

    /** For the applicant and for the company that received the application. */
    @GetMapping("/applications/{id}/cv")
    public ResponseEntity<Resource> cv(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return applicationService.downloadCv(accountId(jwt), id).asAttachment();
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
