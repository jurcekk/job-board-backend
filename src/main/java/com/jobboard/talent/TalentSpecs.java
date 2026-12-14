package com.jobboard.talent;

import com.jobboard.common.Like;
import com.jobboard.common.Text;
import com.jobboard.reference.SkillService;
import com.jobboard.reference.SkillSpecs;
import com.jobboard.user.User;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/** The talent search, built like the job search (JobSpecs) and sharing its pieces (Like, SkillSpecs). */
final class TalentSpecs {

    private TalentSpecs() {
    }

    static Specification<User> matching(TalentSearchRequest filters) {
        List<Specification<User>> specs = new ArrayList<>();
        // Never optional: only people who chose to be found.
        specs.add((user, query, cb) -> cb.isTrue(user.get("profilePublic")));
        String q = Text.trimToNull(filters.q());
        if (q != null) {
            String pattern = Like.contains(q);
            specs.add((user, query, cb) -> cb.or(
                    cb.like(user.get("headline"), pattern, Like.ESCAPE),
                    cb.like(user.get("bio"), pattern, Like.ESCAPE)));
        }
        if (filters.country() != null) {
            String country = Text.countryCode(filters.country());
            specs.add((user, query, cb) -> cb.equal(user.get("country"), country));
        }
        String city = Text.trimToNull(filters.city());
        if (city != null) {
            specs.add((user, query, cb) -> cb.equal(user.get("city"), city));
        }
        if (filters.skills() != null) {
            filters.skills().stream().map(SkillService::normalize).distinct()
                    .forEach(skill -> specs.add(SkillSpecs.hasSkill(skill)));
        }
        return Specification.allOf(specs);
    }
}
