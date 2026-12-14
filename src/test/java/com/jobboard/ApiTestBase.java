package com.jobboard;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base class for API tests: the whole app runs against the Testcontainers MySQL, and requests go
 * through MockMvcTester. Because every subclass has exactly the same setup, Spring starts the app
 * (and MySQL) once and reuses it for all of them.
 * <p>
 * Unlike @DataJpaTest, these tests are not rolled back (the app commits its own transactions, like
 * in production), so every table is emptied before each test instead. Only the fixed lists that
 * Flyway fills (categories, industries) are kept.
 * <p>
 * Emails go to {@link RecordingMailSender} instead of a mail server.
 */
@SpringBootTest(properties = "app.storage.root=" + ApiTestBase.UPLOADS)
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingMailSender.class})
public abstract class ApiTestBase {

    /** Uploaded files go here during tests (inside target/, so "mvn clean" removes them). */
    protected static final String UPLOADS = "target/test-uploads";

    /** The password of every account the helpers below create. */
    protected static final String PASSWORD = "correct-horse";

    protected static final Pattern VERIFICATION_LINK =
            Pattern.compile("http://localhost:5173/verify-email\\?token=([A-Za-z0-9_-]+)");

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected RecordingMailSender mail;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void forgetSentEmails() {
        mail.reset();
    }

    @BeforeEach
    void emptyTheUploadFolder() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of(UPLOADS));
        Files.createDirectories(Path.of(UPLOADS));
    }

    /** The files currently in the upload folder. */
    protected static List<Path> uploadedFiles() {
        try (Stream<Path> files = Files.list(Path.of(UPLOADS))) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @BeforeEach
    void emptyAllTables() {
        // One connection for everything: FOREIGN_KEY_CHECKS only applies to the connection that sets it.
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (Statement statement = connection.createStatement()) {
                List<String> tables = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
                          AND table_name NOT IN ('flyway_schema_history', 'categories', 'industries')
                        """)) {
                    while (rows.next()) {
                        tables.add(rows.getString(1));
                    }
                }
                statement.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String table : tables) {
                    statement.execute("TRUNCATE TABLE `" + table + "`");
                }
                statement.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
            return null;
        });
    }

    /** A POST request with a JSON body, ready for assertThat(...). */
    protected MockMvcTester.MockMvcRequestBuilder postJson(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    /** A GET request sent by a logged-in caller. */
    protected MockMvcTester.MockMvcRequestBuilder getWithToken(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    /** A POST request with a JSON body, sent by a logged-in caller. */
    protected MockMvcTester.MockMvcRequestBuilder postJsonWithToken(String uri, String accessToken, String json) {
        return postJson(uri, json).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    /** A DELETE request sent by a logged-in caller. */
    protected MockMvcTester.MockMvcRequestBuilder deleteWithToken(String uri, String accessToken) {
        return mvc.delete().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    /** A multipart PUT (a file upload, as an HTML form sends it), sent by a logged-in caller. */
    protected MockMvcTester.MockMultipartMvcRequestBuilder uploadWithToken(String uri, String accessToken,
                                                                         MockMultipartFile file) {
        return mvc.put().uri(uri).multipart().file(file).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
    }

    /** A PUT request with a JSON body, sent by a logged-in caller. */
    protected MockMvcTester.MockMvcRequestBuilder putJsonWithToken(String uri, String accessToken, String json) {
        return mvc.put().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    // ---- Accounts: register, verify, log in -------------------------------------------------------

    protected void registerUser(String email) {
        assertThat(postJson("/api/v1/auth/register/user", """
                {"email": "%s", "password": "%s", "firstName": "Anna", "lastName": "Novak"}
                """.formatted(email, PASSWORD)))
                .hasStatus(HttpStatus.CREATED);
    }

    protected void registerCompany(String email) {
        assertThat(postJson("/api/v1/auth/register/company", """
                {"email": "%s", "password": "%s", "name": "Acme"}
                """.formatted(email, PASSWORD)))
                .hasStatus(HttpStatus.CREATED);
    }

    /** Reads the token from the link in the newest verification email, like a person clicking it would. */
    protected String verificationTokenSentTo(String email) {
        return tokenFromNewestEmail(email, VERIFICATION_LINK);
    }

    /** The token from the first link matching {@code link} in the newest email to this address. */
    protected String tokenFromNewestEmail(String email, Pattern link) {
        List<SimpleMailMessage> emails = mail.sentTo(email);
        assertThat(emails).as("emails sent to " + email).isNotEmpty();
        Matcher matcher = link.matcher(emails.getLast().getText());
        assertThat(matcher.find()).as("the email contains a link like " + link).isTrue();
        return matcher.group(1);
    }

    /** Clicks the link in the verification email. */
    protected void verifyEmail(String email) {
        assertThat(postJson("/api/v1/auth/verify-email", """
                {"token": "%s"}
                """.formatted(verificationTokenSentTo(email))))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    protected MockMvcTester.MockMvcRequestBuilder login(String email, String password) {
        return postJson("/api/v1/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password));
    }

    /** Reads one value from a response's JSON body, e.g. jsonValue(result, "$.id"). */
    protected static <T> T jsonValue(MvcTestResult result, String jsonPath) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), jsonPath);
    }

    /** Logs in a verified account and returns its access token. */
    protected String accessTokenFor(String email) {
        MvcTestResult result = login(email, PASSWORD).exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return jsonValue(result, "$.accessToken");
    }

    /** A new USER account, verified and logged in. Returns its access token. */
    protected String accessTokenOfNewUser(String email) {
        registerUser(email);
        verifyEmail(email);
        return accessTokenFor(email);
    }

    /** A new COMPANY account, verified and logged in. Returns its access token. */
    protected String accessTokenOfNewCompany(String email) {
        registerCompany(email);
        verifyEmail(email);
        return accessTokenFor(email);
    }
}
