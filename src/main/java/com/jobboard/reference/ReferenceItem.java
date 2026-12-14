package com.jobboard.reference;

/** One entry of a reference list: a category, an industry or a skill. */
public record ReferenceItem(Long id, String name) {

    public static ReferenceItem of(Category category) {
        return new ReferenceItem(category.getId(), category.getName());
    }

    public static ReferenceItem of(Industry industry) {
        return new ReferenceItem(industry.getId(), industry.getName());
    }

    public static ReferenceItem of(Skill skill) {
        return new ReferenceItem(skill.getId(), skill.getName());
    }
}
