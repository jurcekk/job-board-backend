package com.jobboard.auth;

import com.jobboard.ApiTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

class LoginThrottleApiTests extends ApiTestBase {

    @BeforeEach
    void annaHasAnAccount() {
        registerUser("anna@example.com");
        verifyEmail("anna@example.com");
    }

    @Test
    void afterFiveWrongPasswordsEvenTheRightOneMustWait() {
        for (int attempt = 0; attempt < LoginThrottle.MAX_FAILURES; attempt++) {
            assertThat(from("10.0.0.1", login("anna@example.com", "wrong-password"))).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(from("10.0.0.1", login("anna@example.com", PASSWORD)))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Too many wrong passwords. Try again in 15 minutes, or reset your password.");
    }

    @Test
    void someoneElseCannotLockYouOut() {
        for (int attempt = 0; attempt < LoginThrottle.MAX_FAILURES; attempt++) {
            from("10.0.0.66", login("anna@example.com", "wrong-password")).exchange();
        }

        assertThat(from("10.0.0.1", login("anna@example.com", PASSWORD))).hasStatus(HttpStatus.OK);
    }

    @Test
    void theRightPasswordStartsTheCountAgain() {
        for (int attempt = 0; attempt < LoginThrottle.MAX_FAILURES - 1; attempt++) {
            from("10.0.0.1", login("anna@example.com", "wrong-password")).exchange();
        }
        assertThat(from("10.0.0.1", login("anna@example.com", PASSWORD))).hasStatus(HttpStatus.OK);

        for (int attempt = 0; attempt < LoginThrottle.MAX_FAILURES - 1; attempt++) {
            from("10.0.0.1", login("anna@example.com", "wrong-password")).exchange();
        }
        assertThat(from("10.0.0.1", login("anna@example.com", PASSWORD))).hasStatus(HttpStatus.OK);
    }

    private static MockMvcTester.MockMvcRequestBuilder from(String address, MockMvcTester.MockMvcRequestBuilder request) {
        return request.with(mock -> {
            mock.setRemoteAddr(address);
            return mock;
        });
    }
}
