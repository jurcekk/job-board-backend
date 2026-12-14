package com.jobboard.user;

import com.jobboard.file.FileInfo;
import com.jobboard.reference.Skill;

import java.util.List;

/**
 * The logged-in user's own profile, with everything on it, so a profile page needs one request.
 * Skills are sorted by name; work experience and education newest first.
 */
public record UserProfileResponse(Long id, String email, String firstName, String lastName, String headline,
                                  String bio, String phone, String city, String country, boolean profilePublic,
                                  List<String> skills, List<WorkExperienceResponse> experiences,
                                  List<EducationResponse> educations, FileInfo cv) {

    static UserProfileResponse from(User user, List<WorkExperienceResponse> experiences,
                                    List<EducationResponse> educations) {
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
                user.getSkills().stream().map(Skill::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList(),
                experiences,
                educations,
                FileInfo.of(user.getCv()));
    }
}
