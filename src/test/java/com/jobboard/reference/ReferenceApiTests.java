package com.jobboard.reference;

import com.jobboard.ApiTestBase;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceApiTests extends ApiTestBase {

    @Autowired
    private SkillRepository skills;

    @Test
    void anyoneCanReadTheCategoriesInAlphabeticalOrder() {
        assertThat(mvc.get().uri("/api/v1/categories"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$[*].name").convertTo(InstanceOfAssertFactories.list(String.class))
                .hasSize(16)
                .startsWith("Customer Service", "Data & Analytics", "Design & UX")
                .contains("Software Development")
                .isSorted();
    }

    @Test
    void anyoneCanReadTheIndustries() {
        assertThat(mvc.get().uri("/api/v1/industries"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$[*].name").convertTo(InstanceOfAssertFactories.list(String.class))
                .hasSize(15)
                .contains("Information Technology", "Financial Services")
                .isSorted();
    }

    @Test
    void skillAutocompleteMatchesTheStartIgnoringCase() {
        skills.save(new Skill("Java"));
        skills.save(new Skill("JavaScript"));
        skills.save(new Skill("Kotlin"));

        assertThat(mvc.get().uri("/api/v1/skills?q=JA"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$[*].name").asArray().containsExactly("Java", "JavaScript");
    }

    @Test
    void skillAutocompleteTreatsWildcardsAsPlainText() {
        skills.save(new Skill("Java"));

        assertThat(mvc.get().uri("/api/v1/skills").param("q", "%"))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    void skillAutocompleteReturnsAtMost20() {
        for (int i = 10; i < 35; i++) {
            skills.save(new Skill("Skill " + i));
        }

        assertThat(mvc.get().uri("/api/v1/skills?q=skill"))
                .bodyJson().extractingPath("$").asArray().hasSize(20);
    }
}
