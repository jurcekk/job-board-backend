package com.jobboard.user;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A LocalDate must come back from MySQL exactly as it went in, whatever time zone this computer is in.
 * (CI runs in UTC, where date bugs hide; this test also runs on developer machines in Europe.)
 */
class DateRoundTripApiTests extends ApiTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aDateIsStoredAndReadBackUnchanged() {
        String token = accessTokenOfNewUser("anna@example.com");
        assertThat(postJsonWithToken("/api/v1/users/me/experiences", token, """
                {"jobTitle": "Developer", "companyName": "Acme", "startDate": "2022-03-01", "endDate": "2023-01-31"}
                """)).hasStatus(HttpStatus.CREATED);

        assertThat(jdbc.queryForObject("SELECT CAST(start_date AS CHAR) FROM work_experiences", String.class))
                .as("stored in MySQL (JVM time zone: %s)", TimeZone.getDefault().getID())
                .isEqualTo("2022-03-01");
        assertThat(getWithToken("/api/v1/users/me/experiences", token))
                .bodyJson().isLenientlyEqualTo("""
                        [{"startDate": "2022-03-01", "endDate": "2023-01-31"}]
                        """);
    }
}
