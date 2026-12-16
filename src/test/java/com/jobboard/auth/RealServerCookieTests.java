package com.jobboard.auth;

import com.jobboard.RecordingMailSender;
import com.jobboard.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The cookies as a real server sends them, over HTTP. MockMvc collects cookies in its own way and hid a bug
 * once: a Set-Cookie written by the controller replaced the XSRF-TOKEN cookie added by a filter.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.dev-data.enabled=false", "app.storage.root=target/test-uploads"})
@Import({TestcontainersConfiguration.class, RecordingMailSender.class})
class RealServerCookieTests {

    private static final Pattern LINK = Pattern.compile("/verify-email\\?token=([A-Za-z0-9_-]+)");

    @LocalServerPort
    private int port;

    @Autowired
    private RecordingMailSender mail;

    private final HttpClient http = HttpClient.newHttpClient();
    private final Map<String, String> cookies = new LinkedHashMap<>();

    @Test
    void loginSetsAllThreeCookiesAndLaterAnswersLeaveTheCsrfTokenAlone() throws Exception {
        String email = "real-server-" + System.nanoTime() + "@example.com";
        send("POST", "/api/v1/auth/register/user", """
                {"email": "%s", "password": "correct-horse", "firstName": "Anna", "lastName": "Novak"}
                """.formatted(email));
        Matcher link = LINK.matcher(mail.sentTo(email).getLast().getText());
        assertThat(link.find()).isTrue();
        send("POST", "/api/v1/auth/verify-email", """
                {"token": "%s"}
                """.formatted(link.group(1)));

        // A browser that comes for the first time: the login answer must bring all three cookies at once.
        cookies.clear();
        HttpResponse<String> login = send("POST", "/api/v1/auth/login", """
                {"email": "%s", "password": "correct-horse"}
                """.formatted(email));

        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(names(login)).contains("jb_access", "jb_refresh", "XSRF-TOKEN");
        String csrf = cookies.get("XSRF-TOKEN");

        HttpResponse<String> change = send("PUT", "/api/v1/users/me/skills", """
                {"skills": ["Java"]}
                """);
        assertThat(change.statusCode()).isEqualTo(200);
        assertThat(names(change)).doesNotContain("XSRF-TOKEN");

        HttpResponse<String> refresh = send("POST", "/api/v1/auth/refresh", null);
        assertThat(refresh.statusCode()).isEqualTo(204);
        assertThat(names(refresh)).contains("jb_access", "jb_refresh");
        assertThat(cookies.get("XSRF-TOKEN")).isEqualTo(csrf);
    }

    /** Sends cookies and the CSRF header like a browser running our page, and keeps the cookies it gets. */
    private HttpResponse<String> send(String method, String path, String json) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        if (json != null) {
            request.header("Content-Type", "application/json");
        }
        if (!cookies.isEmpty()) {
            request.header("Cookie", cookies.entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining("; ")));
        }
        if (cookies.containsKey("XSRF-TOKEN")) {
            request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        for (String header : response.headers().allValues("Set-Cookie")) {
            String pair = header.split(";", 2)[0];
            cookies.put(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
        }
        return response;
    }

    private static List<String> names(HttpResponse<String> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .map(header -> header.substring(0, header.indexOf('='))).toList();
    }
}
