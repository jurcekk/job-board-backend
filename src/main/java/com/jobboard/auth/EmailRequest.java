package com.jobboard.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Just an email address: "send me a new verification link" (and later "I forgot my password"). */
public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {
}
