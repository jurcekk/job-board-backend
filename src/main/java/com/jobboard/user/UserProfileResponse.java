package com.jobboard.user;

/** The logged-in user's own profile. More fields (headline, bio, ...) come in M2. */
public record UserProfileResponse(Long id, String email, String firstName, String lastName) {

    static UserProfileResponse from(User user) {
        return new UserProfileResponse(
                user.getAccountId(), user.getAccount().getEmail(), user.getFirstName(), user.getLastName());
    }
}
