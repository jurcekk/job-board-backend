package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static com.jobboard.auth.EndpointAccessTests.Access.COMPANY;
import static com.jobboard.auth.EndpointAccessTests.Access.LOGGED_IN;
import static com.jobboard.auth.EndpointAccessTests.Access.PUBLIC;
import static com.jobboard.auth.EndpointAccessTests.Access.REFRESH_COOKIE;
import static com.jobboard.auth.EndpointAccessTests.Access.USER;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who may call each endpoint, as one table. The first test compares the table with the endpoints the
 * application really has, so a new endpoint can't be added without deciding who may call it.
 * <p>
 * Only refusals are sent (no token, wrong role), so no request here changes any data: Spring Security
 * answers 401 or 403 before a controller runs.
 */
class EndpointAccessTests extends ApiTestBase {

    /** REFRESH_COOKIE: public for Spring Security, but only the login's refresh cookie gets past the controller. */
    enum Access { PUBLIC, REFRESH_COOKIE, LOGGED_IN, USER, COMPANY }

    record Endpoint(HttpMethod method, String path, Access access) {

        String key() {
            return method.name() + " " + path;
        }

        /** "/api/v1/jobs/{id}" → "/api/v1/jobs/1". The ids don't need to exist: access is checked first. */
        String samplePath() {
            return path.replace("{publicId}", UUID.randomUUID().toString()).replaceAll("\\{[^}]+}", "1");
        }
    }

    private static final List<Endpoint> ENDPOINTS = List.of(
            // Anyone
            new Endpoint(HttpMethod.POST, "/api/v1/auth/register/user", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/register/company", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/verify-email", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/resend-verification", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/login", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/refresh", REFRESH_COOKIE),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/logout", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/forgot-password", PUBLIC),
            new Endpoint(HttpMethod.POST, "/api/v1/auth/reset-password", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/categories", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/industries", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/skills", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/jobs", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/jobs/{id}", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/companies", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/companies/{id}", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/companies/{id}/jobs", PUBLIC),
            new Endpoint(HttpMethod.GET, "/api/v1/companies/{id}/logo", PUBLIC),
            // Any logged-in account
            new Endpoint(HttpMethod.GET, "/api/v1/account", LOGGED_IN),
            new Endpoint(HttpMethod.PUT, "/api/v1/account/password", LOGGED_IN),
            new Endpoint(HttpMethod.DELETE, "/api/v1/account", LOGGED_IN),
            new Endpoint(HttpMethod.GET, "/api/v1/applications/{id}/cv", LOGGED_IN),
            // Job seekers
            new Endpoint(HttpMethod.GET, "/api/v1/users/me", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me/skills", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/experiences", USER),
            new Endpoint(HttpMethod.POST, "/api/v1/users/me/experiences", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me/experiences/{id}", USER),
            new Endpoint(HttpMethod.DELETE, "/api/v1/users/me/experiences/{id}", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/educations", USER),
            new Endpoint(HttpMethod.POST, "/api/v1/users/me/educations", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me/educations/{id}", USER),
            new Endpoint(HttpMethod.DELETE, "/api/v1/users/me/educations/{id}", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/cv", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me/cv", USER),
            new Endpoint(HttpMethod.DELETE, "/api/v1/users/me/cv", USER),
            new Endpoint(HttpMethod.POST, "/api/v1/jobs/{jobId}/applications", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/applications", USER),
            new Endpoint(HttpMethod.POST, "/api/v1/applications/{id}/withdraw", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/saved-jobs", USER),
            new Endpoint(HttpMethod.PUT, "/api/v1/users/me/saved-jobs/{jobId}", USER),
            new Endpoint(HttpMethod.DELETE, "/api/v1/users/me/saved-jobs/{jobId}", USER),
            new Endpoint(HttpMethod.GET, "/api/v1/users/me/invitations", USER),
            new Endpoint(HttpMethod.POST, "/api/v1/users/me/invitations/{id}/decline", USER),
            // Companies
            new Endpoint(HttpMethod.GET, "/api/v1/companies/me", COMPANY),
            new Endpoint(HttpMethod.PUT, "/api/v1/companies/me", COMPANY),
            new Endpoint(HttpMethod.PUT, "/api/v1/companies/me/logo", COMPANY),
            new Endpoint(HttpMethod.DELETE, "/api/v1/companies/me/logo", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/companies/me/jobs", COMPANY),
            new Endpoint(HttpMethod.POST, "/api/v1/jobs", COMPANY),
            new Endpoint(HttpMethod.PUT, "/api/v1/jobs/{id}", COMPANY),
            new Endpoint(HttpMethod.POST, "/api/v1/jobs/{id}/publish", COMPANY),
            new Endpoint(HttpMethod.POST, "/api/v1/jobs/{id}/close", COMPANY),
            new Endpoint(HttpMethod.DELETE, "/api/v1/jobs/{id}", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/jobs/{jobId}/applications", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/applications/{id}", COMPANY),
            new Endpoint(HttpMethod.PATCH, "/api/v1/applications/{id}/status", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/talent", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/talent/{publicId}", COMPANY),
            new Endpoint(HttpMethod.POST, "/api/v1/talent/{publicId}/invitations", COMPANY),
            new Endpoint(HttpMethod.GET, "/api/v1/companies/me/invitations", COMPANY));

    /** Spring MVC's list of every @GetMapping, @PostMapping, ... in the application. */
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void theTableListsEveryEndpointOfTheApplication() {
        List<String> real = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(EndpointAccessTests::keys)
                .filter(key -> key.contains(" /api/"))
                .toList();

        assertThat(real).containsExactlyInAnyOrderElementsOf(ENDPOINTS.stream().map(Endpoint::key).toList());
    }

    @Test
    void withoutATokenOnlyPublicEndpointsLetYouIn() {
        SoftAssertions softly = new SoftAssertions(); // collects every failure instead of stopping at the first
        for (Endpoint endpoint : ENDPOINTS) {
            int status = send(endpoint, null);
            if (endpoint.access() == PUBLIC) {
                softly.assertThat(status).as(endpoint.key()).isNotIn(401, 403);
            } else if (endpoint.access() == REFRESH_COOKIE) {
                softly.assertThat(status).as(endpoint.key()).isEqualTo(401); // no cookie, nothing to renew
            } else {
                softly.assertThat(status).as(endpoint.key()).isEqualTo(401);
            }
        }
        softly.assertAll();
    }

    @Test
    void eachRoleIsRefusedTheOtherRolesEndpoints() {
        String user = accessTokenOfNewUser("anna@example.com");
        String company = accessTokenOfNewCompany("hr@acme.eu");

        SoftAssertions softly = new SoftAssertions();
        for (Endpoint endpoint : ENDPOINTS) {
            switch (endpoint.access()) {
                case USER -> softly.assertThat(send(endpoint, company)).as(endpoint.key()).isEqualTo(403);
                case COMPANY -> softly.assertThat(send(endpoint, user)).as(endpoint.key()).isEqualTo(403);
                // A token isn't a refresh cookie.
                case REFRESH_COOKIE -> softly.assertThat(send(endpoint, user)).as(endpoint.key()).isEqualTo(401);
                // Let in (the answer is then 400 or 404: no body was sent, no such id).
                case PUBLIC, LOGGED_IN -> {
                    // Logging out ends the login it's sent with, so it gets logins of its own.
                    boolean logout = endpoint.path().endsWith("/logout");
                    softly.assertThat(send(endpoint, logout ? accessTokenFor("anna@example.com") : user))
                            .as(endpoint.key() + " as user").isNotIn(401, 403);
                    softly.assertThat(send(endpoint, logout ? accessTokenFor("hr@acme.eu") : company))
                            .as(endpoint.key() + " as company").isNotIn(401, 403);
                }
            }
        }
        softly.assertAll();
    }

    /**
     * Swagger UI shows a lock on the endpoints that need a token (see OpenApiConfig). Compared with the
     * same table, so the docs can't claim something the security rules don't do.
     */
    @Test
    void theApiDocsShowWhichEndpointsNeedAToken() {
        MvcTestResult result = mvc.get().uri("/v3/api-docs").exchange();
        assertThat(result).hasStatusOk().bodyJson()
                .extractingPath("$.components.securitySchemes.bearerAuth.scheme").isEqualTo("bearer");
        JsonNode paths = JsonMapper.builder().build()
                .readTree(result.getResponse().getContentAsByteArray()).path("paths");

        SoftAssertions softly = new SoftAssertions();
        for (Endpoint endpoint : ENDPOINTS) {
            JsonNode operation = paths.path(endpoint.path()).path(endpoint.method().name().toLowerCase());
            softly.assertThat(operation.isMissingNode()).as(endpoint.key() + " is documented").isFalse();
            // "security": [] cancels the API-wide requirement: no token needed.
            boolean documentedAsPublic = operation.has("security") && operation.get("security").isEmpty();
            softly.assertThat(documentedAsPublic).as(endpoint.key() + " documented as public")
                    .isEqualTo(endpoint.access() == PUBLIC || endpoint.access() == REFRESH_COOKIE);
        }
        softly.assertAll();
    }

    private int send(Endpoint endpoint, String token) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.method(endpoint.method()).uri(endpoint.samplePath());
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request.exchange().getResponse().getStatus();
    }

    /** One mapping can stand for several methods and paths: "GET /a", "GET /b", ... */
    private static Stream<String> keys(RequestMappingInfo info) {
        return info.getPathPatternsCondition().getPatternValues().stream()
                .flatMap(path -> info.getMethodsCondition().getMethods().stream()
                        .map(method -> method.name() + " " + path));
    }
}
