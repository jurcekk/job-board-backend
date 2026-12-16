package com.jobboard.deletion;

import com.jobboard.auth.AuthCookies;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** DELETE /api/v1/account, for any logged-in account. */
@RestController
@RequestMapping("/api/v1/account")
public class AccountDeletionController {

    private final AccountDeletionService deletionService;
    private final AuthCookies cookies;

    public AccountDeletionController(AccountDeletionService deletionService, AuthCookies cookies) {
        this.deletionService = deletionService;
        this.cookies = cookies;
    }

    /**
     * DELETE with a body: allowed by HTTP and supported by Spring and browsers' fetch(). The password
     * belongs in the body, not the URL, where it would end up in server logs.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeleteAccountRequest request,
                       HttpServletResponse response) {
        deletionService.delete(Long.valueOf(jwt.getSubject()), request.password());
        // The logins are gone with the account; the cookies are deleted too, so the browser stops sending them.
        cookies.addLoggedOut(response);
    }
}
