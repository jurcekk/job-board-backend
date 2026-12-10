package com.jobboard.auth;

/** What an emailed link is for. Stored as text in account_tokens.type. */
public enum TokenType {
    EMAIL_VERIFICATION,
    PASSWORD_RESET
}
