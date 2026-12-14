package com.jobboard.talent;

import com.jobboard.user.EducationResponse;
import com.jobboard.user.User;
import com.jobboard.user.WorkExperienceResponse;

import java.util.List;
import java.util.UUID;

/** A whole anonymous profile: what the person does and has done, but not who they are. */
public record TalentProfile(UUID publicId, String headline, String bio, String city, String country,
                            List<String> skills, List<WorkExperienceResponse> experiences,
                            List<EducationResponse> educations) {

    static TalentProfile of(User user, List<WorkExperienceResponse> experiences, List<EducationResponse> educations) {
        return new TalentProfile(user.getPublicId(), user.getHeadline(), user.getBio(), user.getCity(),
                user.getCountry(), TalentSummary.skillNames(user), experiences, educations);
    }
}
