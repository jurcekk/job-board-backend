package com.jobboard.reference;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

/** Search conditions about skills, for any entity that has a "skills" collection (jobs and users). */
public final class SkillSpecs {

    private SkillSpecs() {
    }

    /**
     * {@code EXISTS (SELECT ... FROM <links> JOIN skills WHERE same row AND name = :skill)}. One such
     * condition per skill means "has all of them". A subquery, not a JOIN on the main query: a join would
     * return each row once per matching skill. The name comparison ignores case (the column's collation).
     *
     * @param <T> JobPosting or User: generic, so both searches share this code
     */
    public static <T> Specification<T> hasSkill(String skillName) {
        String name = SkillService.normalize(skillName);
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<T> sameRow = subquery.correlate(root);
            Join<T, Skill> skill = sameRow.join("skills");
            subquery.select(skill.get("id")).where(cb.equal(skill.get("name"), name));
            return cb.exists(subquery);
        };
    }
}
