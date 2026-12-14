package com.jobboard.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** JSON body of POST /api/v1/auth/register/company. Country and description come later (M2). */
public record RegisterCompanyRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @ValidPassword String password,
        @NotBlank @Size(max = 200) String name
) {
}
