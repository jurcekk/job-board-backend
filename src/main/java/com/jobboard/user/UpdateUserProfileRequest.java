package com.jobboard.user;

import com.jobboard.common.validation.EuCountry;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The whole editable profile: PUT replaces everything, so a field left out (or blank) is cleared.
 * profilePublic must be sent explicitly, so nobody's profile turns private or public by accident.
 */
public record UpdateUserProfileRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 150) String headline,
        @Size(max = 5000) String bio,
        @Pattern(regexp = "\\+?[0-9 ()/-]{6,30}", message = "must be a phone number, e.g. +386 1 234 5678")
        String phone,
        @Size(max = 100) String city,
        @EuCountry String country,
        @NotNull Boolean profilePublic) {
}
