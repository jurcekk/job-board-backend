package com.jobboard.company;

import com.jobboard.common.validation.EuCountry;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The whole editable company profile: PUT replaces everything, so a field left out (or blank) is cleared.
 * companySize is one of S_1_10, S_11_50, S_51_200, S_201_500, S_501_1000, S_1000_PLUS; anything else is a 400.
 */
public record UpdateCompanyProfileRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 5000) String description,
        @Size(max = 255) @Pattern(regexp = "https?://\\S+", message = "must start with http:// or https://")
        String websiteUrl,
        Long industryId,
        CompanySize companySize,
        @Size(max = 100) String city,
        @EuCountry String country) {
}
