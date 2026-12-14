package com.jobboard.user;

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

/**
 * CRUD: Create (POST), Read (GET), Update (PUT), Delete (DELETE) for the user's work experience.
 * {id} in the URL is a "path variable": @PathVariable copies it into the method parameter.
 */
@RestController
@RequestMapping("/api/v1/users/me/experiences")
public class WorkExperienceController {

    private final UserHistoryService history;

    public WorkExperienceController(UserHistoryService history) {
        this.history = history;
    }

    @GetMapping
    public List<WorkExperienceResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return history.listExperiences(accountId(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkExperienceResponse add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WorkExperienceRequest request) {
        return history.addExperience(accountId(jwt), request);
    }

    @PutMapping("/{id}")
    public WorkExperienceResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                         @Valid @RequestBody WorkExperienceRequest request) {
        return history.updateExperience(accountId(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        history.deleteExperience(accountId(jwt), id);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
