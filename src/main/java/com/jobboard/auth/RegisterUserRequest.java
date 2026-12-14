package com.jobboard.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * JSON body of POST /api/v1/auth/register/user. A record is a short immutable class: Java writes the
 * constructor, the accessors (email(), password(), ...), equals, hashCode and toString for us.
 * The annotations are checked by Bean Validation when the controller parameter has @Valid.
 */
public record RegisterUserRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @ValidPassword String password,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName
) {
}
