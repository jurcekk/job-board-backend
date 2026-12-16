package com.jobboard.auth;

import com.jobboard.common.error.UnauthorizedException;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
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
    private final LoginSessionService sessions;
    private final AuthCookies cookies;

    public AuthController(AuthService authService, LoginSessionService sessions, AuthCookies cookies) {
        this.authService = authService;
        this.sessions = sessions;
        this.cookies = cookies;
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

    /**
     * 200 with a token and the login cookies, 401 for a wrong email or password, 403 while the email isn't
     * verified, 429 after too many wrong passwords.
     * <p>
     * getRemoteAddr() is the caller's address. Behind the reverse proxy in production, Spring reads it from the
     * proxy's X-Forwarded-For header instead (server.forward-headers-strategy in application-prod.yaml).
     */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http,
                               HttpServletResponse response) {
        LoginSessionService.Tokens tokens = authService.login(request, http.getRemoteAddr());
        cookies.addLoggedIn(response, tokens);
        return LoginResponse.of(tokens);
    }

    /**
     * Renews the login with the refresh cookie: 204 with new cookies. When the login has ended, 401 with
     * cookies that delete the old ones, so the browser stops sending them.
     */
    @PostMapping("/refresh")
    public ResponseEntity<ProblemDetail> refresh(
            @CookieValue(name = AuthCookies.REFRESH, required = false) String refreshToken, HttpServletResponse response) {
        try {
            cookies.addLoggedIn(response, sessions.refresh(refreshToken));
            return ResponseEntity.noContent().build();
        } catch (UnauthorizedException ended) {
            cookies.addLoggedOut(response);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ended.getMessage()));
        }
    }

    /**
     * Ends the login and deletes the cookies. Always 204: logging out twice, or without a login, is fine.
     * API tools that have only the access token can log out by sending it as usual.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = AuthCookies.REFRESH, required = false) String refreshToken,
                       @AuthenticationPrincipal Jwt accessToken, HttpServletResponse response) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            sessions.end(refreshToken);
        } else if (accessToken != null) {
            sessions.end(accessToken);
        }
        cookies.addLoggedOut(response);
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
