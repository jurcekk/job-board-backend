package com.jobboard.auth;

/**
 * An event: "this account needs a new verification link". {@link AuthService} publishes it and
 * {@link AuthMailer} sends the email. The token exists only here and in the email, never in the database.
 */
record VerificationEmailRequested(Long accountId, String email, String token) {
}
