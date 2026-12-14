package com.jobboard.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * No @Email or @ValidPassword here: at login we only check whether the pair matches an account.
 * Telling someone "that isn't a valid password" would only give hints.
 */
public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {
}
