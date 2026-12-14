package com.jobboard.reference;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    /** Case-insensitive, because the column's collation is: findByName("JAVA") finds "Java". */
    Optional<Skill> findByName(String name);

    /**
     * For autocomplete: WHERE name LIKE 'ja%' ORDER BY name LIMIT 20. Spring Data escapes % and _ in
     * the prefix, so they are matched literally instead of acting as wildcards.
     */
    List<Skill> findTop20ByNameStartingWithOrderByNameAsc(String prefix);
}
