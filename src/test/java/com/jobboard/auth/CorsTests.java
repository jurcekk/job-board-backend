package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A browser sends the "Origin" header itself; these tests act like one. The frontend's origin in dev
 * and tests is app.frontend-url = http://localhost:5173.
 */
class CorsTests extends ApiTestBase {

    private static final String FRONTEND = "http://localhost:5173";

    @Test
    void theFrontendMaySendATokenAndJson() {
        // The preflight: "may I send a POST with these headers?" No token needed for the question itself.
        MvcTestResult preflight = mvc.method(HttpMethod.OPTIONS).uri("/api/v1/jobs")
                .header(HttpHeaders.ORIGIN, FRONTEND)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type")
                .exchange();

        assertThat(preflight)
                .hasStatus(HttpStatus.OK)
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND)
                .hasHeader(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600");
        assertThat(preflight.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS))
                .contains("POST", "PATCH", "DELETE");
    }

    @Test
    void theFrontendMayReadTheAnswerAndTheDownloadFilename() {
        assertThat(mvc.get().uri("/api/v1/categories").header(HttpHeaders.ORIGIN, FRONTEND))
                .hasStatus(HttpStatus.OK)
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND)
                .hasHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION);
    }

    @Test
    void otherSitesAreRefused() {
        assertThat(mvc.method(HttpMethod.OPTIONS).uri("/api/v1/jobs")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }
}
