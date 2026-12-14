package com.jobboard.user;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in user's own profile. Only accounts with the USER role get here (see SecurityConfig).
 * The account id always comes from the token's "sub" claim, so "me" is always the caller.
 */
@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public UserProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getProfile(accountId(jwt));
    }

    @PutMapping
    public UserProfileResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody UpdateUserProfileRequest request) {
        return userService.updateProfile(accountId(jwt), request);
    }

    @PutMapping("/skills")
    public UserProfileResponse replaceSkills(@AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody UpdateSkillsRequest request) {
        return userService.replaceSkills(accountId(jwt), request);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
