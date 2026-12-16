package com.jobboard.auth;

/**
 * What a client gets after logging in. The names follow the OAuth 2 standard's token response.
 * <p>
 * Browsers also get the login as two httpOnly cookies (see AuthCookies), which the web app uses instead:
 * it never touches the token. The body is for API tools such as Swagger UI, curl and the tests.
 *
 * @param accessToken send it with every request as the header "Authorization: Bearer &lt;accessToken&gt;"
 * @param tokenType   always "Bearer": whoever holds ("bears") the token is let in, so keep it secret
 * @param expiresIn   seconds until the token stops working; then log in again (or refresh with the cookie)
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {

    static LoginResponse of(LoginSessionService.Tokens tokens) {
        return new LoginResponse(tokens.accessToken(), "Bearer", tokens.accessValidFor().toSeconds());
    }
}
