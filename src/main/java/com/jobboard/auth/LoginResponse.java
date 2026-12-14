package com.jobboard.auth;

/**
 * What a client gets after logging in. The names follow the OAuth 2 standard's token response.
 *
 * @param accessToken send it with every request as the header "Authorization: Bearer &lt;accessToken&gt;"
 * @param tokenType   always "Bearer": whoever holds ("bears") the token is let in, so keep it secret
 * @param expiresIn   seconds until the token stops working; then log in again
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
}
