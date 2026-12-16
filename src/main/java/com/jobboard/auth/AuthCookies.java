package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.time.Duration;
import java.util.Set;

/**
 * The two login cookies the web app uses instead of keeping tokens in JavaScript.
 * <ul>
 *   <li><b>HttpOnly</b>: the page's scripts can't read them, so an injected script can't steal the login.</li>
 *   <li><b>Secure</b> (outside local development): sent over HTTPS only.</li>
 *   <li><b>SameSite=Strict</b>: the browser leaves them off requests that another website starts.</li>
 *   <li><b>Path</b>: the access cookie goes only to {@code /api}, the refresh cookie only to
 *       {@code /api/v1/auth}, so neither travels with requests that don't need it.</li>
 * </ul>
 * API tools and the tests keep using the "Authorization: Bearer" header, which works as before.
 */
@Component
public class AuthCookies {

    public static final String ACCESS = "jb_access";
    public static final String REFRESH = "jb_refresh";
    static final String ACCESS_PATH = "/api";
    static final String REFRESH_PATH = "/api/v1/auth";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final boolean secure;

    public AuthCookies(AppProperties app) {
        this.secure = app.session().secureCookies();
    }

    /**
     * Adds the cookies of a new or renewed login to the response.
     * <p>
     * Added to the servlet response directly, not as ResponseEntity headers: Spring writes those with
     * setHeader, which would replace the XSRF-TOKEN cookie that a filter has already added.
     */
    public void addLoggedIn(HttpServletResponse response, LoginSessionService.Tokens tokens) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(ACCESS, tokens.accessToken(), ACCESS_PATH, tokens.accessValidFor()));
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(REFRESH, tokens.refreshToken(), REFRESH_PATH, tokens.refreshValidFor()));
    }

    /** Adds cookies that make the browser delete both login cookies. */
    public void addLoggedOut(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(ACCESS, "", ACCESS_PATH, Duration.ZERO));
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(REFRESH, "", REFRESH_PATH, Duration.ZERO));
    }

    private String cookie(String name, String value, String path, Duration maxAge) {
        // Max-Age equal to the token's lifetime: the browser drops the cookie when the token stops working.
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build()
                .toString();
    }

    /**
     * Whether a request needs the CSRF check (see SecurityConfig). Cookies are sent by the browser on its own,
     * which is what a forged request from another site relies on. A request that changes something and
     * carries a login cookie must therefore also prove it comes from our page, with the X-XSRF-TOKEN header.
     * Requests with an Authorization header are left alone: another site can't make a browser add one.
     */
    static boolean needsCsrfCheck(HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod()) || request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            return false;
        }
        return WebUtils.getCookie(request, ACCESS) != null || WebUtils.getCookie(request, REFRESH) != null;
    }
}
