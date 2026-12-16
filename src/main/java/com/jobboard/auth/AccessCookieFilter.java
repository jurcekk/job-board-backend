package com.jobboard.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Lets the access cookie log the caller in, by handing its token on as an "Authorization: Bearer" header.
 * <p>
 * Why a header, and why here? Spring Security skips the CSRF check for requests that carry a bearer token,
 * because another website can't make a browser add one. That's true of a header but not of a cookie. So
 * this filter runs after the CSRF check (see SecurityConfig): a request with only the cookie is checked
 * first, and logged in afterwards.
 * <p>
 * The cookie is ignored under /api/v1/auth: those endpoints are public, and refreshing or logging out must
 * still work when the cookie holds a token that has run out or whose login has ended.
 */
final class AccessCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Cookie cookie = WebUtils.getCookie(request, AuthCookies.ACCESS);
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (cookie == null || cookie.getValue().isBlank() || request.getHeader(HttpHeaders.AUTHORIZATION) != null
                || path.startsWith(AuthCookies.REFRESH_PATH + "/")) {
            chain.doFilter(request, response);
            return;
        }
        String authorization = "Bearer " + cookie.getValue();
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name) ? authorization : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                return HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)
                        ? Collections.enumeration(List.of(authorization))
                        : super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                List<String> names = Collections.list(super.getHeaderNames());
                names.add(HttpHeaders.AUTHORIZATION);
                return Collections.enumeration(names);
            }
        }, response);
    }
}
