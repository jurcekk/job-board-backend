package com.jobboard.auth;

/** An event: "send this account a password reset link". {@link AuthMailer} sends it after the commit. */
record PasswordResetRequested(Long accountId, String email, String token) {
}
