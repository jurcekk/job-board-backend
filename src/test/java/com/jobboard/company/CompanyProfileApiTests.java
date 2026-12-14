package com.jobboard.company;

import com.jobboard.ApiTestBase;
import com.jobboard.reference.Industry;
import com.jobboard.reference.IndustryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class CompanyProfileApiTests extends ApiTestBase {

    private static final String ME = "/api/v1/companies/me";

    @Autowired
    private IndustryRepository industries;

    @Test
    void aNewCompanyHasOnlyItsName() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(getWithToken(ME, token))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"email": "hr@acme.eu", "name": "Acme", "description": null, "websiteUrl": null,
                         "industry": null, "companySize": null, "city": null, "country": null}
                        """);
    }

    @Test
    void theWholeProfileCanBeUpdated() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        Industry it = industries.findAllByOrderByNameAsc().stream()
                .filter(industry -> industry.getName().equals("Information Technology"))
                .findFirst().orElseThrow();

        assertThat(putJsonWithToken(ME, token, """
                {"name": "Acme GmbH", "description": "We build rockets.", "websiteUrl": "https://acme.example",
                 "industryId": %d, "companySize": "S_51_200", "city": "Berlin", "country": "de"}
                """.formatted(it.getId())))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"name": "Acme GmbH", "description": "We build rockets.", "websiteUrl": "https://acme.example",
                         "industry": {"id": %d, "name": "Information Technology"}, "companySize": "S_51_200",
                         "city": "Berlin", "country": "DE"}
                        """.formatted(it.getId()));

        assertThat(getWithToken(ME, token))
                .bodyJson().extractingPath("$.industry.name").isEqualTo("Information Technology");
    }

    @Test
    void fieldsLeftOutAreCleared() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        putJsonWithToken(ME, token, """
                {"name": "Acme", "city": "Berlin", "companySize": "S_1_10"}
                """).exchange();

        assertThat(putJsonWithToken(ME, token, """
                {"name": "Acme"}
                """))
                .bodyJson().isLenientlyEqualTo("""
                        {"city": null, "companySize": null}
                        """);
    }

    @Test
    void rejectsInvalidFields() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(putJsonWithToken(ME, token, """
                {"name": " ", "websiteUrl": "acme.example", "country": "CH"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("country", "name", "websiteUrl");
    }

    @Test
    void rejectsAnUnknownIndustry() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(putJsonWithToken(ME, token, """
                {"name": "Acme", "industryId": 999999}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("Unknown industry: 999999.");
    }

    @Test
    void rejectsAnUnknownCompanySize() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(putJsonWithToken(ME, token, """
                {"name": "Acme", "companySize": "HUGE"}
                """))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aUserCannotEditACompanyProfile() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(putJsonWithToken(ME, token, """
                {"name": "Fake"}
                """))
                .hasStatus(HttpStatus.FORBIDDEN);
    }
}
