package com.jobboard.auth;

/**
 * What the API returns about an account. A separate class from the {@link Account} entity on purpose:
 * the response decides exactly which fields leave the server (never the password hash), and the
 * database table can change without changing the API.
 */
public record AccountResponse(Long id, String email, Role role, boolean emailVerified) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getEmail(), account.getRole(), account.isEmailVerified());
    }
}
