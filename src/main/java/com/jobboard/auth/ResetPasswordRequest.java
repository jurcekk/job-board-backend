package com.jobboard.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The token from the link in the reset email, and the new password. */
public record ResetPasswordRequest(@NotBlank @Size(max = 100) String token,
                                   @NotNull @ValidPassword String newPassword) {
}
