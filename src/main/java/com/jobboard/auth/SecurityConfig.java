package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Who may call what. Every request passes through Spring Security's filters before it reaches a
 * controller: they read the JWT from the "Authorization: Bearer ..." header or the login cookie, check its
 * signature, expiry and login, and then apply the rules below. Ownership ("is this your job?") is checked
 * in the services.
 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", // Swagger UI and the OpenAPI JSON it reads
            "/actuator/health/**", // "is it running?", for Docker and hosting platforms; says only UP or DOWN
            "/error" // Spring's error page, so real errors aren't hidden behind a 401
    };

    /** Reference lists anyone may read (GET only). */
    private static final String[] PUBLIC_LISTS = {"/api/v1/categories", "/api/v1/industries", "/api/v1/skills"};

    /** Hashes and checks passwords. A bean, so AuthService (and tests) get it injected. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Signs tokens at login (JwtService). HS256: one shared secret both signs and checks. */
    @Bean
    JwtEncoder jwtEncoder(AppProperties app) {
        return NimbusJwtEncoder.withSecretKey(secretKey(app)).algorithm(MacAlgorithm.HS256).build();
    }

    /**
     * Checks the tokens that come back: the signature must match, "exp" must not have passed, and the
     * login ("sid") must not have ended, on an account that still exists. A JWT can't be cancelled once
     * issued, so without that last check logging out, changing the password or deleting an account would
     * only take effect when the token runs out. It costs one lookup by primary key per request.
     */
    @Bean
    JwtDecoder jwtDecoder(AppProperties app, LoginSessionRepository sessions) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(app)).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> loginStillActive = jwt -> {
            String sessionId = jwt.getClaimAsString(JwtService.SESSION_CLAIM);
            return sessionId != null && sessions.isActive(Long.valueOf(sessionId), Long.valueOf(jwt.getSubject()))
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "The login has ended.", null));
        };
        // createDefault() checks "exp" (and "nbf"); setting our own validator replaces it, so we keep both.
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), loginStillActive));
        return decoder;
    }

    /**
     * CORS. A browser lets a page read answers from another origin (scheme + host + port) only if that
     * server says so. The frontend runs on another origin (http://localhost:5173 in dev), so we allow exactly
     * that one. Before a request with a token or a JSON body, the browser first asks with OPTIONS (a
     * "preflight"); Spring answers it from this configuration, before any login check.
     * <p>
     * CORS protects people using browsers; curl and Postman ignore it. Credentials stay off: the web app
     * reaches the API through its own address (its server forwards /api to us), where login cookies work
     * without CORS. This setting is for scripts on the frontend's origin that call the API directly.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties app) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(app.frontendUrl()));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        // Response headers the frontend's JavaScript may read: the filename of a CV download.
        cors.setExposedHeaders(List.of(HttpHeaders.CONTENT_DISPOSITION));
        // The browser may reuse a preflight answer for an hour instead of asking before every request.
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }

    private static SecretKey secretKey(AppProperties app) {
        return new SecretKeySpec(app.jwt().secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /**
     * @param errorResolver Spring MVC's exception handling, which calls our GlobalExceptionHandler.
     *                      Security errors happen in filters, before any controller, so we pass them
     *                      on by hand: that way 401 and 403 use the same ProblemDetail format as the rest.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AppProperties app,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errorResolver)
            throws Exception {

        // 401: no token, or a broken, forged or expired one.
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            // Adds the standard "WWW-Authenticate: Bearer ..." header, which says why the token was refused.
            new BearerTokenAuthenticationEntryPoint().commence(request, response, exception);
            errorResolver.resolveException(request, response, null, exception);
        };
        // 403: a valid token, but the wrong role; or a request with login cookies that failed the CSRF check.
        AccessDeniedHandler forbidden = (request, response, exception) ->
                errorResolver.resolveException(request, response, null, exception);

        http
                // CSRF (cross-site request forgery): a page on another website makes the browser send a request
                // here, and the browser adds our login cookies by itself. SameSite=Strict cookies already stop
                // that in today's browsers; this check is the second lock. spa(): the token comes in the
                // JavaScript-readable cookie XSRF-TOKEN, and our page sends it back in the X-XSRF-TOKEN header,
                // which another site can't do. Only requests with login cookies are checked (see AuthCookies).
                .csrf(csrf -> csrf.spa()
                        .csrfTokenRepository(csrfCookie(app))
                        .requireCsrfProtectionMatcher(AuthCookies::needsCsrfCheck)
                        // Spring renews the token whenever someone logs in, which suits server sessions. Without
                        // sessions every request "logs in" again, and the token would change with every answer.
                        .sessionAuthenticationStrategy((authentication, request, response) -> { }))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                // After the CSRF check, before the login check: the access cookie counts as a bearer token.
                .addFilterBefore(new AccessCookieFilter(), BearerTokenAuthenticationFilter.class)
                // Uses the corsConfigurationSource bean above.
                .cors(Customizer.withDefaults())
                // No server-side session: every request proves who it is with its token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // The rules are checked top to bottom; the first one that matches the request wins.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/**").permitAll() // register, login, ...
                        .requestMatchers(HttpMethod.GET, PUBLIC_LISTS).permitAll()
                        .requestMatchers("/api/v1/users/me/**").hasRole(Role.USER.name())
                        .requestMatchers("/api/v1/companies/me/**").hasRole(Role.COMPANY.name())
                        // Public reading. After the /me rule, so "me" never counts as a public company id.
                        // "*" is exactly one path segment: /jobs/* doesn't match /jobs/1/applications.
                        .requestMatchers(HttpMethod.GET, "/api/v1/jobs", "/api/v1/jobs/*",
                                "/api/v1/companies", "/api/v1/companies/*",
                                "/api/v1/companies/*/jobs", "/api/v1/companies/*/logo").permitAll()
                        // Creating and changing jobs: companies only. Which job is whose is checked in the service.
                        .requestMatchers(HttpMethod.POST, "/api/v1/jobs").hasRole(Role.COMPANY.name())
                        .requestMatchers(HttpMethod.PUT, "/api/v1/jobs/*").hasRole(Role.COMPANY.name())
                        .requestMatchers(HttpMethod.POST, "/api/v1/jobs/*/publish", "/api/v1/jobs/*/close")
                        .hasRole(Role.COMPANY.name())
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/jobs/*").hasRole(Role.COMPANY.name())
                        // Applications: users apply and withdraw.
                        .requestMatchers(HttpMethod.POST, "/api/v1/jobs/*/applications",
                                "/api/v1/applications/*/withdraw").hasRole(Role.USER.name())
                        // ... companies review them. The CV of an application (/applications/*/cv) is for
                        // both sides, so it only needs a login (anyRequest below); the service checks whose it is.
                        .requestMatchers(HttpMethod.GET, "/api/v1/jobs/*/applications", "/api/v1/applications/*")
                        .hasRole(Role.COMPANY.name())
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/applications/*/status").hasRole(Role.COMPANY.name())
                        .requestMatchers("/api/v1/talent/**").hasRole(Role.COMPANY.name())
                        .anyRequest().authenticated())
                // Read the JWT on every request (header or cookie) and log the caller in for that request.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(rolesFromToken()))
                        .authenticationEntryPoint(unauthorized))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden));
        return http.build();
    }

    /** The XSRF-TOKEN cookie, with the same Secure setting as the login cookies. Path "/" so the page can read it. */
    private static CookieCsrfTokenRepository csrfCookie(AppProperties app) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.secure(app.session().secureCookies()).sameSite("Strict").path("/"));
        return repository;
    }

    /**
     * The CSRF cookie is made only when something asks for the token. This asks on every request, so a browser
     * without one gets it with its first answer, before it sends anything that needs it.
     */
    static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
            chain.doFilter(request, response);
        }
    }

    /**
     * Turns the token's claim "role": "USER" into the authority "ROLE_USER", which is what
     * hasRole("USER") above looks for.
     */
    private static JwtAuthenticationConverter rolesFromToken() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(JwtService.ROLE_CLAIM);
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }
}
