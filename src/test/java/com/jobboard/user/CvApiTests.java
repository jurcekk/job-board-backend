package com.jobboard.user;

import com.jobboard.ApiTestBase;
import com.jobboard.file.StoredFileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class CvApiTests extends ApiTestBase {

    private static final String CV = "/api/v1/users/me/cv";
    private static final byte[] PDF = "%PDF-1.7\n% a tiny test file\n".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private StoredFileRepository files;

    @Test
    void uploadsACv() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(uploadWithToken(CV, token, pdf("My CV.pdf")))
                .hasStatus(HttpStatus.OK)
                .bodyJson().isLenientlyEqualTo("""
                        {"filename": "My CV.pdf", "contentType": "application/pdf", "sizeBytes": %d}
                        """.formatted(PDF.length));

        assertThat(uploadedFiles()).singleElement().satisfies(path -> {
            // Stored under a random name, never the client's.
            assertThat(path.getFileName().toString()).matches("[0-9a-f-]{36}");
            assertThat(Files.readAllBytes(path)).isEqualTo(PDF);
        });
        assertThat(getWithToken("/api/v1/users/me", token))
                .bodyJson().extractingPath("$.cv.filename").isEqualTo("My CV.pdf");
    }

    @Test
    void downloadsTheCvAsAnAttachment() {
        String token = accessTokenOfNewUser("anna@example.com");
        uploadWithToken(CV, token, pdf("My CV.pdf")).exchange();

        MvcTestResult result = getWithToken(CV, token).exchange();

        assertThat(result)
                .hasStatus(HttpStatus.OK)
                .hasContentType(MediaType.APPLICATION_PDF);
        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(PDF);
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("My CV.pdf");
    }

    @Test
    void aNewCvReplacesTheOldOneAndItsFile() {
        String token = accessTokenOfNewUser("anna@example.com");
        uploadWithToken(CV, token, pdf("old.pdf")).exchange();
        Path oldFile = uploadedFiles().getFirst();

        assertThat(uploadWithToken(CV, token, pdf("new.pdf"))).hasStatus(HttpStatus.OK);

        assertThat(oldFile).doesNotExist();
        assertThat(uploadedFiles()).hasSize(1);
        assertThat(files.count()).isEqualTo(1);
        assertThat(getWithToken("/api/v1/users/me", token)).bodyJson().extractingPath("$.cv.filename").isEqualTo("new.pdf");
    }

    @Test
    void deletesTheCv() {
        String token = accessTokenOfNewUser("anna@example.com");
        uploadWithToken(CV, token, pdf("cv.pdf")).exchange();

        assertThat(deleteWithToken(CV, token)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(uploadedFiles()).isEmpty();
        assertThat(files.count()).isZero();
        assertThat(getWithToken(CV, token)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(deleteWithToken(CV, token)).hasStatus(HttpStatus.NO_CONTENT); // nothing left: still fine
    }

    @Test
    void withoutACvTheDownloadIs404() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(getWithToken(CV, token))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("You haven't uploaded a CV.");
    }

    @Test
    void aFileThatOnlyPretendsToBeAPdfIsRefused() {
        String token = accessTokenOfNewUser("anna@example.com");
        MockMultipartFile fake = new MockMultipartFile("file", "cv.pdf", "application/pdf",
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        assertThat(uploadWithToken(CV, token, fake))
                .hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .bodyJson().extractingPath("$.detail").isEqualTo("The CV must be a PDF file.");
        assertThat(uploadedFiles()).isEmpty();
    }

    @Test
    void aCvLargerThan5MbIsRefused() {
        String token = accessTokenOfNewUser("anna@example.com");
        byte[] big = Arrays.copyOf(PDF, 5 * 1024 * 1024 + 1);

        assertThat(uploadWithToken(CV, token, new MockMultipartFile("file", "big.pdf", "application/pdf", big)))
                .hasStatus(HttpStatus.CONTENT_TOO_LARGE)
                .bodyJson().extractingPath("$.detail").isEqualTo("The CV can be at most 5 MB.");
    }

    @Test
    void anEmptyFileOrNoFileIsRefused() {
        String token = accessTokenOfNewUser("anna@example.com");

        assertThat(uploadWithToken(CV, token, new MockMultipartFile("file", "cv.pdf", "application/pdf", new byte[0])))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(uploadWithToken(CV, token, new MockMultipartFile("wrong-name", "cv.pdf", "application/pdf", PDF)))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void companiesHaveNoCv() {
        String token = accessTokenOfNewCompany("hr@acme.eu");

        assertThat(uploadWithToken(CV, token, pdf("cv.pdf"))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(uploadedFiles()).isEmpty();
    }

    private static MockMultipartFile pdf(String filename) {
        return new MockMultipartFile("file", filename, "application/pdf", PDF);
    }
}
