package com.jobboard.application;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A job seeker's applications (USER accounts only; see SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
public class UserApplicationController {

    private final UserApplicationService applicationService;

    public UserApplicationController(UserApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    /** required = false: applying without a cover letter needs no body at all. */
    @PostMapping("/jobs/{jobId}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public MyApplicationResponse apply(@AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId,
                                       @Valid @RequestBody(required = false) ApplyRequest request) {
        return applicationService.apply(userId(jwt), jobId, request);
    }

    @GetMapping("/users/me/applications")
    public List<MyApplicationResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return applicationService.listMine(userId(jwt));
    }

    @PostMapping("/applications/{id}/withdraw")
    public MyApplicationResponse withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return applicationService.withdraw(userId(jwt), id);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
