package com.jobboard;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Base class for API tests: the whole app runs against the Testcontainers MySQL, and requests go
 * through MockMvcTester. Because every subclass has exactly the same setup, Spring starts the app
 * (and MySQL) once and reuses it for all of them.
 * <p>
 * Unlike @DataJpaTest, these tests are not rolled back (the app commits its own transactions, like
 * in production), so every table is emptied before each test instead.
 * <p>
 * Emails go to {@link RecordingMailSender} instead of a mail server.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingMailSender.class})
public abstract class ApiTestBase {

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
    void emptyAllTables() {
        // One connection for everything: FOREIGN_KEY_CHECKS only applies to the connection that sets it.
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (Statement statement = connection.createStatement()) {
                List<String> tables = new ArrayList<>();
                try (ResultSet rows = statement.executeQuery("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
                          AND table_name <> 'flyway_schema_history'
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
}
