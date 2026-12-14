package com.jobboard.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Our own settings from the "app:" section of application*.yaml, as one type-safe object:
 * {@code app.frontend-url} becomes {@code frontendUrl()}. Inject it like any other bean.
 * <p>
 * @Validated: the app refuses to start when a setting is missing, instead of failing later,
 * e.g. when the first email is sent.
 *
 * @param frontendUrl where the web frontend runs; links in emails point there
 * @param mailFrom    the sender of every email
 * @param jwt         the login tokens ({@code app.jwt.*})
 * @param storage     where uploaded files go ({@code app.storage.*})
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(@NotBlank String frontendUrl, @NotBlank String mailFrom, @Valid @NotNull Jwt jwt,
                            @Valid @NotNull Storage storage) {

    /**
     * @param secret   signs the tokens. HS256 needs at least 256 bits, so at least 32 characters.
     * @param validFor how long a token works, e.g. "1h"; Spring turns that text into a Duration
     */
    public record Jwt(@NotBlank @Size(min = 32) String secret, @NotNull Duration validFor) {
    }

    /** @param root the folder for uploaded files, e.g. "./uploads"; created at startup if missing */
    public record Storage(@NotBlank String root) {
    }
}
