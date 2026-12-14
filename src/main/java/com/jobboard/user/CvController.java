package com.jobboard.user;

import com.jobboard.file.FileInfo;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploads use multipart/form-data, the format an HTML file input sends: the request body is split into
 * "parts", and the part named "file" holds the bytes. @RequestPart picks that part out.
 */
@RestController
@RequestMapping("/api/v1/users/me/cv")
public class CvController {

    private final UserCvService cvService;

    public CvController(UserCvService cvService) {
        this.cvService = cvService;
    }

    /** A PDF of at most 5 MB. Replaces the current CV. */
    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FileInfo upload(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file) {
        return cvService.upload(accountId(jwt), file);
    }

    @GetMapping
    public ResponseEntity<Resource> download(@AuthenticationPrincipal Jwt jwt) {
        return cvService.download(accountId(jwt)).asAttachment();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt) {
        cvService.delete(accountId(jwt));
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
