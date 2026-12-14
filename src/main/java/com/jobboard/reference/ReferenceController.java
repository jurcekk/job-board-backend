package com.jobboard.reference;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public lists for filling in forms and filters: anyone can read them, no login needed.
 * Tiny read-only lookups, so the controller talks to the repositories directly; a service layer
 * would add nothing here.
 */
@SecurityRequirements // public: no token needed (see OpenApiConfig)
@RestController
@RequestMapping("/api/v1")
public class ReferenceController {

    private final CategoryRepository categories;
    private final IndustryRepository industries;
    private final SkillRepository skills;

    public ReferenceController(CategoryRepository categories, IndustryRepository industries, SkillRepository skills) {
        this.categories = categories;
        this.industries = industries;
        this.skills = skills;
    }

    @GetMapping("/categories")
    public List<ReferenceItem> categories() {
        return categories.findAllByOrderByNameAsc().stream().map(ReferenceItem::of).toList();
    }

    @GetMapping("/industries")
    public List<ReferenceItem> industries() {
        return industries.findAllByOrderByNameAsc().stream().map(ReferenceItem::of).toList();
    }

    /** Autocomplete: up to 20 skills starting with q, e.g. /skills?q=ja → Java, JavaScript. */
    @GetMapping("/skills")
    public List<ReferenceItem> skills(@RequestParam(defaultValue = "") String q) {
        return skills.findTop20ByNameStartingWithOrderByNameAsc(q.strip()).stream().map(ReferenceItem::of).toList();
    }
}
