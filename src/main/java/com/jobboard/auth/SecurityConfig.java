package com.jobboard.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Decides which URLs are public and which need a logged-in account.
 * Public so far: the API documentation and the auth endpoints. Step 4 adds JWT login and the role rules.
 */
@Configuration
public class SecurityConfig {

    /** Hashes and checks passwords. A bean, so AuthService (and tests) get it injected. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static final String[] PUBLIC_PATHS = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", // Swagger UI and the OpenAPI JSON it reads
            "/error" // Spring's error page, so real errors aren't hidden behind a 401
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Tokens will travel in a header, not a cookie, so CSRF protection isn't needed.
                .csrf(AbstractHttpConfigurer::disable)
                // No server-side session: every request must prove who it is on its own.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/**").permitAll() // register, login, ...
                        .anyRequest().authenticated())
                // Answer "401 Unauthorized" instead of showing a login page: this is a JSON API.
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }
}
