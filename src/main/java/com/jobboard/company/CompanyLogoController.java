package com.jobboard.company;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import com.jobboard.file.FileInfo;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/companies")
public class CompanyLogoController {

    private final CompanyLogoService logoService;

    public CompanyLogoController(CompanyLogoService logoService) {
        this.logoService = logoService;
    }

    /** A PNG, JPEG or WebP image of at most 2 MB. Replaces the current logo. COMPANY only. */
    @PutMapping(path = "/me/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FileInfo upload(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file) {
        return logoService.upload(Long.valueOf(jwt.getSubject()), file);
    }

    @DeleteMapping("/me/logo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt) {
        logoService.delete(Long.valueOf(jwt.getSubject()));
    }

    /** Public, so an <img src="..."> tag can show it without a token. */
    @SecurityRequirements // public: no token needed (see OpenApiConfig)
    @GetMapping("/{id}/logo")
    public ResponseEntity<Resource> logo(@PathVariable Long id) {
        return logoService.download(id).inlineCached(Duration.ofMinutes(5));
    }
}
