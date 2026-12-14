package com.jobboard.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP endpoints under /api/v1/auth. @RestController: every method's return value is written as JSON.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * @RequestBody: build the record from the JSON body. @Valid: check its annotations first; if any
     * fails, this method isn't called and the client gets a 400 with the list of invalid fields.
     */
    @PostMapping("/register/user")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse registerUser(@Valid @RequestBody RegisterUserRequest request) {
        return AccountResponse.from(authService.registerUser(request));
    }

    @PostMapping("/register/company")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse registerCompany(@Valid @RequestBody RegisterCompanyRequest request) {
        return AccountResponse.from(authService.registerCompany(request));
    }
}
