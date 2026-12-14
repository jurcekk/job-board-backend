package com.jobboard.talent;

import com.jobboard.common.validation.EuCountry;
import com.jobboard.reference.Skill;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Query parameters of GET /talent, e.g. {@code ?skills=Java&skills=Docker&country=SI}. All optional.
 *
 * @param q      words in the headline or bio
 * @param skills the candidate has ALL of them
 */
public record TalentSearchRequest(
        @Size(max = 100) String q,
        @Size(max = 10) List<@NotBlank @Size(max = Skill.MAX_NAME_LENGTH) String> skills,
        @EuCountry String country,
        @Size(max = 100) String city,
        @Min(0) Integer page,
        @Min(1) @Max(50) Integer size) {

    static final int DEFAULT_SIZE = 20;
}
