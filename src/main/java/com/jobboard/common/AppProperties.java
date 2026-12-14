package com.jobboard.common;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Our own settings from the "app:" section of application*.yaml, as one type-safe object:
 * {@code app.frontend-url} becomes {@code frontendUrl()}. Inject it like any other bean.
 * <p>
 * @Validated: the app refuses to start when a setting is missing, instead of failing later,
 * e.g. when the first email is sent.
 *
 * @param frontendUrl where the web frontend runs; links in emails point there
 * @param mailFrom    the sender of every email
 */
@Validated
@ConfigurationProperties("app")
public record AppProperties(@NotBlank String frontendUrl, @NotBlank String mailFrom) {
}
