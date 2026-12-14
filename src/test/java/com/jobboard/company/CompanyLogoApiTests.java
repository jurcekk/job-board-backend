package com.jobboard.company;

import com.jobboard.ApiTestBase;
import com.jobboard.auth.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class CompanyLogoApiTests extends ApiTestBase {

    private static final String MY_LOGO = "/api/v1/companies/me/logo";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5, 6};

    @Autowired
    private AccountRepository accounts;

    @Test
    void uploadsALogoThatAnyoneCanSee() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(uploadWithToken(MY_LOGO, token, png("acme.png")))
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.contentType").isEqualTo("image/png");

        String logoUrl = "/api/v1/companies/" + companyId() + "/logo";
        assertThat(getWithToken("/api/v1/companies/me", token)).bodyJson().extractingPath("$.logoUrl").isEqualTo(logoUrl);

        MvcTestResult result = mvc.get().uri(logoUrl).exchange(); // no token
        assertThat(result).hasStatus(HttpStatus.OK).hasContentType(MediaType.IMAGE_PNG);
        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(PNG);
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline");
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("max-age=300");
    }

    @Test
    void anUnchangedLogoIsNotSentAgain() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        uploadWithToken(MY_LOGO, token, png("acme.png")).exchange();
        String logoUrl = "/api/v1/companies/" + companyId() + "/logo";
        String etag = mvc.get().uri(logoUrl).exchange().getResponse().getHeader(HttpHeaders.ETAG);

        assertThat(mvc.get().uri(logoUrl).header(HttpHeaders.IF_NONE_MATCH, etag))
                .hasStatus(HttpStatus.NOT_MODIFIED);
    }

    @Test
    void aNewLogoReplacesTheOldFile() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        uploadWithToken(MY_LOGO, token, png("old.png")).exchange();
        Path oldFile = uploadedFiles().getFirst();

        uploadWithToken(MY_LOGO, token, png("new.png")).exchange();

        assertThat(oldFile).doesNotExist();
        assertThat(uploadedFiles()).hasSize(1);
    }

    @Test
    void deletesTheLogo() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        uploadWithToken(MY_LOGO, token, png("acme.png")).exchange();

        assertThat(deleteWithToken(MY_LOGO, token)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(uploadedFiles()).isEmpty();
        assertThat(mvc.get().uri("/api/v1/companies/" + companyId() + "/logo")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(getWithToken("/api/v1/companies/me", token)).bodyJson().extractingPath("$.logoUrl").isNull();
    }

    @Test
    void aPdfIsNotALogo() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        MockMultipartFile pdf = new MockMultipartFile("file", "logo.png", "image/png",
                "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));

        assertThat(uploadWithToken(MY_LOGO, token, pdf))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .bodyJson().extractingPath("$.detail").isEqualTo("The logo must be a PNG, JPEG, WebP file.");
    }

    @Test
    void aLogoLargerThan2MbIsRefused() {
        String token = accessTokenOfNewCompany("hr@acme.eu");
        byte[] big = Arrays.copyOf(PNG, 2 * 1024 * 1024 + 1);

        assertThat(uploadWithToken(MY_LOGO, token, new MockMultipartFile("file", "big.png", "image/png", big)))
                .hasStatus(HttpStatus.CONTENT_TOO_LARGE);
    }

    @Test
    void usersCannotUploadALogo() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(uploadWithToken(MY_LOGO, token, png("logo.png"))).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void noLogoOrNoCompanyIs404() {
        accessTokenOfNewCompany("hr@acme.eu");

        assertThat(mvc.get().uri("/api/v1/companies/" + companyId() + "/logo")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/companies/999999/logo")).hasStatus(HttpStatus.NOT_FOUND);
    }

    private Long companyId() {
        return accounts.findByEmail("hr@acme.eu").orElseThrow().getId();
    }

    private static MockMultipartFile png(String filename) {
        return new MockMultipartFile("file", filename, "image/png", PNG);
    }
}
