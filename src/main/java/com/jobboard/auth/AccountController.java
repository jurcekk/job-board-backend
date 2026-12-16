package com.jobboard.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged-in caller's own login details, whatever their role. */
@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    private final AuthService authService;

    public AccountController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Who is logged in. The web app can't read its own login cookie (it's httpOnly), so it asks here after
     * logging in, and when a page opens, to learn the account's id and role.
     */
    @GetMapping
    public AccountResponse me(@AuthenticationPrincipal Jwt jwt) {
        return AccountResponse.from(authService.account(Long.valueOf(jwt.getSubject())));
    }

    /** Also logs out the account's other devices; this one stays logged in. */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(Long.valueOf(jwt.getSubject()), LoginSessionService.sessionId(jwt), request);
    }
}
