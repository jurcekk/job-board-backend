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

/** CRUD for the user's education; works like {@link WorkExperienceController}. */
@RestController
@RequestMapping("/api/v1/users/me/educations")
public class EducationController {

    private final UserHistoryService history;

    public EducationController(UserHistoryService history) {
        this.history = history;
    }

    @GetMapping
    public List<EducationResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return history.listEducations(accountId(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EducationResponse add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EducationRequest request) {
        return history.addEducation(accountId(jwt), request);
    }

    @PutMapping("/{id}")
    public EducationResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                    @Valid @RequestBody EducationRequest request) {
        return history.updateEducation(accountId(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        history.deleteEducation(accountId(jwt), id);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
