package com.jobboard.talent;

import com.jobboard.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Talent search, for COMPANY accounts (see SecurityConfig). */
@RestController
@RequestMapping("/api/v1/talent")
public class TalentController {

    private final TalentService talentService;

    public TalentController(TalentService talentService) {
        this.talentService = talentService;
    }

    @GetMapping
    public PageResponse<TalentSummary> search(@Valid @ModelAttribute TalentSearchRequest filters) {
        return talentService.search(filters);
    }

    /** A malformed id ("abc") can't become a UUID: 400 before this method runs. */
    @GetMapping("/{publicId}")
    public TalentProfile profile(@PathVariable UUID publicId) {
        return talentService.getProfile(publicId);
    }
}
