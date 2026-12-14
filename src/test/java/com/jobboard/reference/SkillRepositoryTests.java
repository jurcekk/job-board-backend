package com.jobboard.reference;

import com.jobboard.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
class SkillRepositoryTests {

    @Autowired
    private SkillRepository skills;

    @Test
    void findsASkillWhateverTheCase() {
        skills.saveAndFlush(new Skill("Java"));

        assertThat(skills.findByName("JAVA")).hasValueSatisfying(skill -> assertThat(skill.getName()).isEqualTo("Java"));
    }

    @Test
    void theDatabaseRefusesTheSameSkillTwiceInAnotherCase() {
        skills.saveAndFlush(new Skill("Java"));

        assertThatThrownBy(() -> skills.saveAndFlush(new Skill("java")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accentsMakeADifferentSkill() {
        skills.saveAndFlush(new Skill("Resume"));
        skills.saveAndFlush(new Skill("Résumé"));

        assertThat(skills.findByName("résumé")).hasValueSatisfying(skill -> assertThat(skill.getName()).isEqualTo("Résumé"));
    }
}
