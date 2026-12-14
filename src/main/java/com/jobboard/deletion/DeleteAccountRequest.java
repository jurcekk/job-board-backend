package com.jobboard.deletion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {"password": "..."}: a stolen token alone can't delete an account. */
public record DeleteAccountRequest(@NotBlank @Size(max = 200) String password) {
}
