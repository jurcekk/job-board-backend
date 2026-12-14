package com.jobboard.user;

import com.jobboard.reference.Skill;

import java.util.List;

/**
 * The logged-in user's own profile. Skills are sorted by name; the order they were added in isn't stored.
 */
public record UserProfileResponse(Long id, String email, String firstName, String lastName, String headline,
                                  String bio, String phone, String city, String country, boolean profilePublic,
                                  List<String> skills) {

    static UserProfileResponse from(User user) {
        return new UserProfileResponse(
                user.getAccountId(),
                user.getAccount().getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getHeadline(),
                user.getBio(),
                user.getPhone(),
                user.getCity(),
                user.getCountry(),
                user.isProfilePublic(),
                user.getSkills().stream().map(Skill::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList());
    }
}
