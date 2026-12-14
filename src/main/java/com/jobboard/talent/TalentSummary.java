package com.jobboard.talent;

import com.jobboard.reference.Skill;
import com.jobboard.user.User;

import java.util.List;
import java.util.UUID;

/**
 * One anonymous search result. Privacy by design: this record simply has no fields for the name, email,
 * phone or CV, so they can't end up in the response by accident, even if the User entity gains fields.
 */
public record TalentSummary(UUID publicId, String headline, String city, String country, List<String> skills) {

    static TalentSummary of(User user) {
        return new TalentSummary(user.getPublicId(), user.getHeadline(), user.getCity(), user.getCountry(),
                skillNames(user));
    }

    static List<String> skillNames(User user) {
        return user.getSkills().stream().map(Skill::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
}
