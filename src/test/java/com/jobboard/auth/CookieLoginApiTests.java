package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockCookie;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The web app's way of logging in: httpOnly cookies, renewed with the refresh cookie, protected against
 * CSRF. {@link Browser} keeps cookies the way a browser does, so each test reads like what a person does.
 */
class CookieLoginApiTests extends ApiTestBase {

    private static final Pattern RESET_LINK = Pattern.compile("/reset-password\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LoginSessionService sessions;

    @Test
    void loggingInSetsTwoHttpOnlyCookiesAndAReadableCsrfCookie() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");

        MvcTestResult result = login("anna@example.com", PASSWORD).exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        MockCookie access = (MockCookie) result.getResponse().getCookie(AuthCookies.ACCESS);
        assertThat(access).isNotNull();
        assertThat(access.isHttpOnly()).isTrue();
        assertThat(access.getSameSite()).isEqualTo("Strict");
        assertThat(access.getPath()).isEqualTo("/api");
        assertThat(access.getMaxAge()).isEqualTo(Duration.ofMinutes(15).toSeconds());
        // The same token as in the body, for API tools.
        assertThat(access.getValue()).isEqualTo(jsonValue(result, "$.accessToken"));

        MockCookie refresh = (MockCookie) result.getResponse().getCookie(AuthCookies.REFRESH);
        assertThat(refresh).isNotNull();
        assertThat(refresh.isHttpOnly()).isTrue();
        assertThat(refresh.getSameSite()).isEqualTo("Strict");
        assertThat(refresh.getPath()).isEqualTo("/api/v1/auth");
        assertThat(refresh.getMaxAge()).isEqualTo(Duration.ofDays(30).toSeconds());

        Cookie csrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrf).isNotNull();
        assertThat(csrf.isHttpOnly()).as("the page's JavaScript must read it").isFalse();
    }

    @Test
    void theCookieLogsYouInAndTellsWhoYouAre() {
        Browser browser = loggedInUser("anna@example.com");

        assertThat(browser.get("/api/v1/account"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "anna@example.com", "role": "USER", "emailVerified": true}
                        """);
        assertThat(browser.get("/api/v1/users/me")).hasStatus(HttpStatus.OK);
    }

    @Test
    void aChangeSentWithCookiesNeedsTheCsrfHeader() {
        Browser browser = loggedInUser("anna@example.com");

        assertThat(browser.withoutCsrfHeader().putJson("/api/v1/users/me/skills", """
                {"skills": ["Java"]}
                """))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("CSRF");
        assertThat(browser.putJson("/api/v1/users/me/skills", """
                {"skills": ["Java"]}
                """)).hasStatus(HttpStatus.OK);
    }

    @Test
    void aRefusedRequestBringsANewCsrfCookieSoTheAppCanTryAgain() {
        Browser browser = loggedInUser("anna@example.com");
        browser.cookies.remove("XSRF-TOKEN");

        MvcTestResult refused = browser.putJson("/api/v1/users/me/skills", """
                {"skills": ["Java"]}
                """);

        assertThat(refused).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(browser.cookies).containsKey("XSRF-TOKEN");
        assertThat(browser.putJson("/api/v1/users/me/skills", """
                {"skills": ["Java"]}
                """)).hasStatus(HttpStatus.OK);
    }

    @Test
    void refreshingGivesNewCookies() {
        Browser browser = loggedInUser("anna@example.com");
        String oldRefresh = browser.cookie(AuthCookies.REFRESH);

        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.NO_CONTENT);

        // A new access token too, though within the same second it comes out identical (it counts in seconds).
        assertThat(browser.cookie(AuthCookies.ACCESS)).isNotBlank();
        assertThat(browser.cookie(AuthCookies.REFRESH)).isNotEqualTo(oldRefresh);
        assertThat(browser.get("/api/v1/account")).hasStatus(HttpStatus.OK);
    }

    @Test
    void refreshingWorksEvenWhenTheAccessCookieIsNoLongerValid() {
        Browser browser = loggedInUser("anna@example.com");
        browser.cookies.put(AuthCookies.ACCESS, "not-a-valid-token");

        assertThat(browser.get("/api/v1/account")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(browser.get("/api/v1/account")).hasStatus(HttpStatus.OK);
    }

    @Test
    void aRefreshTokenUsedTwiceEndsTheLoginForEveryoneHoldingIt() {
        Browser browser = loggedInUser("anna@example.com");
        Browser thief = browser.copy();
        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.NO_CONTENT);

        MvcTestResult reused = thief.post("/api/v1/auth/refresh");

        assertThat(reused).hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().extractingPath("$.detail").isEqualTo("Your login has ended. Log in again.");
        assertThat(thief.cookies).doesNotContainKeys(AuthCookies.ACCESS, AuthCookies.REFRESH);
        // The real person is logged out too: nobody can tell who of the two copied the token.
        assertThat(browser.get("/api/v1/account")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshingWithoutACookieIsRefused() {
        assertThat(mvc.post().uri("/api/v1/auth/refresh"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void aLoginUnusedFor30DaysCanNoLongerBeRenewed() {
        Browser browser = loggedInUser("anna@example.com");
        jdbc.update("UPDATE login_sessions SET expires_at = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(2))) /* days: the column is UTC, this computer may not be */);

        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loggingOutEndsTheLoginAtOnceAndDeletesTheCookies() {
        Browser browser = loggedInUser("anna@example.com");
        String accessToken = browser.cookie(AuthCookies.ACCESS);

        assertThat(browser.post("/api/v1/auth/logout")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(browser.cookies).doesNotContainKeys(AuthCookies.ACCESS, AuthCookies.REFRESH);
        // The access token would still have minutes left, but its login is over.
        assertThat(getWithToken("/api/v1/account", accessToken)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(browser.post("/api/v1/auth/refresh")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void apiToolsLogOutWithTheirToken() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(mvc.post().uri("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken("/api/v1/account", token)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void changingThePasswordLogsOutTheOtherDevicesOnly() {
        String laptop = accessTokenOfNewUser("anna@example.com");
        String phone = accessTokenFor("anna@example.com");

        assertThat(putJsonWithToken("/api/v1/account/password", laptop, """
                {"currentPassword": "%s", "newPassword": "a-brand-new-password"}
                """.formatted(PASSWORD))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken("/api/v1/account", laptop)).hasStatus(HttpStatus.OK);
        assertThat(getWithToken("/api/v1/account", phone)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void resettingThePasswordLogsOutEveryDevice() {
        String token = accessTokenOfNewUser("anna@example.com");
        assertThat(postJson("/api/v1/auth/forgot-password", """
                {"email": "anna@example.com"}
                """)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(postJson("/api/v1/auth/reset-password", """
                {"token": "%s", "newPassword": "a-brand-new-password"}
                """.formatted(tokenFromNewestEmail("anna@example.com", RESET_LINK)))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(getWithToken("/api/v1/account", token)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void closingACompanyEndsItsLoginsAndDeletesTheCookies() {
        registerCompany("hr@acme.eu");
        verifyEmail("hr@acme.eu");
        Browser browser = new Browser();
        assertThat(browser.postJson("/api/v1/auth/login", """
                {"email": "hr@acme.eu", "password": "%s"}
                """.formatted(PASSWORD))).hasStatus(HttpStatus.OK);
        String token = browser.cookie(AuthCookies.ACCESS);

        assertThat(browser.deleteJson("/api/v1/account", """
                {"password": "%s"}
                """.formatted(PASSWORD))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(browser.cookies).doesNotContainKeys(AuthCookies.ACCESS, AuthCookies.REFRESH);
        assertThat(getWithToken("/api/v1/companies/me", token)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void finishedLoginsAreDeletedAfterAWeek() {
        accessTokenOfNewUser("anna@example.com");
        accessTokenFor("anna@example.com");
        jdbc.update("UPDATE login_sessions SET ended_at = ? WHERE id = (SELECT MIN(id) FROM (SELECT id FROM login_sessions) s)",
                Timestamp.from(Instant.now().minus(Duration.ofDays(8))));

        sessions.deleteFinishedSessions();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM login_sessions", Integer.class)).isEqualTo(1);
    }

    private Browser loggedInUser(String email) {
        registerUser(email);
        verifyEmail(email);
        Browser browser = new Browser();
        assertThat(browser.postJson("/api/v1/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, PASSWORD))).hasStatus(HttpStatus.OK);
        return browser;
    }

    /**
     * Keeps cookies like a browser: stores what Set-Cookie sends, deletes what it expires, sends them all back.
     * Like the web app, it copies the XSRF-TOKEN cookie into the X-XSRF-TOKEN header of every change.
     */
    private class Browser {

        final Map<String, String> cookies = new LinkedHashMap<>();
        private boolean csrfHeader = true;

        String cookie(String name) {
            return cookies.get(name);
        }

        Browser copy() {
            Browser copy = new Browser();
            copy.cookies.putAll(cookies);
            return copy;
        }

        Browser withoutCsrfHeader() {
            Browser copy = copy();
            copy.csrfHeader = false;
            return copy;
        }

        MvcTestResult get(String uri) {
            return send(mvc.get().uri(uri), false);
        }

        MvcTestResult post(String uri) {
            return send(mvc.post().uri(uri), true);
        }

        MvcTestResult postJson(String uri, String json) {
            return send(mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json), true);
        }

        MvcTestResult putJson(String uri, String json) {
            return send(mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json), true);
        }

        MvcTestResult deleteJson(String uri, String json) {
            return send(mvc.delete().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json), true);
        }

        private MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request, boolean change) {
            if (!cookies.isEmpty()) {
                request = request.cookie(cookies.entrySet().stream()
                        .map(entry -> new Cookie(entry.getKey(), entry.getValue())).toArray(Cookie[]::new));
            }
            if (change && csrfHeader && cookies.containsKey("XSRF-TOKEN")) {
                request = request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
            }
            MvcTestResult result = request.exchange();
            for (Cookie cookie : result.getResponse().getCookies()) {
                if (cookie.getMaxAge() == 0) {
                    cookies.remove(cookie.getName());
                } else {
                    cookies.put(cookie.getName(), cookie.getValue());
                }
            }
            return result;
        }
    }
}
