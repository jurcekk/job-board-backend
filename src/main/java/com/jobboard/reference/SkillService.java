package com.jobboard.reference;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Turns the skill names a client sends into Skill rows, creating the ones nobody has used yet. */
@Service
public class SkillService {

    private final SkillRepository skills;

    public SkillService(SkillRepository skills) {
        this.skills = skills;
    }

    /**
     * Each name is looked up in the database, which ignores case (see V2), so "JAVA" finds an existing
     * "Java" and the first spelling wins. Names typed twice ("java", "Java") end up as one skill.
     * Runs inside the caller's transaction (@Transactional joins it).
     */
    @Transactional
    public Set<Skill> findOrCreate(Collection<String> names) {
        Set<Skill> result = new LinkedHashSet<>();
        for (String raw : names) {
            String name = normalize(raw);
            result.add(skills.findByName(name).orElseGet(() -> skills.save(new Skill(name))));
        }
        return result;
    }

    /** "  Spring   Boot " → "Spring Boot". */
    public static String normalize(String name) {
        return name.strip().replaceAll("\\s+", " ");
    }
}
