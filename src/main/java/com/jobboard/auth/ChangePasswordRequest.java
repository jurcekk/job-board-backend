package com.jobboard.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Asking for the current password too means a stolen token (or an unlocked laptop) isn't enough
 * to take over the account.
 */
public record ChangePasswordRequest(@NotBlank @Size(max = 200) String currentPassword,
                                    @NotNull @ValidPassword String newPassword) {
}
