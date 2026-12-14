package com.jobboard.auth;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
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
@SecurityRequirements // public: no token needed (see OpenApiConfig)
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

    /** 204 No Content: it worked, and there is nothing to send back. */
    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request.token());
    }

    /** 200 with a token, 401 for a wrong email or password, 403 while the email isn't verified. */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** Always 204, whether the email is registered or not. The link in the email works for 1 hour. */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody EmailRequest request) {
        authService.forgotPassword(request.email());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
    }

    /** Always 204, whether the email is unknown, unverified or already verified. */
    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendVerification(@Valid @RequestBody EmailRequest request) {
        authService.resendVerification(request.email());
    }
}
