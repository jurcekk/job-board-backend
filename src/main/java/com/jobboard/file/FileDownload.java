package com.jobboard.file;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * A file on its way to a client: what we know about it, plus its content as a Resource. Spring streams a
 * Resource to the response in small chunks, so a 5 MB CV never has to sit in memory as one byte array.
 */
public record FileDownload(StoredFile file, Resource content) {

    /** "Save as": the browser downloads it under its original name. */
    public ResponseEntity<Resource> asAttachment() {
        return response(ContentDisposition.attachment());
    }

    /**
     * "Show it", for public images such as logos, with caching:
     * <ul>
     *   <li>Cache-Control: browsers and proxies may keep the image for {@code maxAge} without asking again.</li>
     *   <li>ETag: a fingerprint of this exact file (its storage key; a new upload gets a new key). After
     *       maxAge, the browser asks "If-None-Match: &lt;etag&gt;", and if nothing changed Spring answers
     *       304 Not Modified with no body.</li>
     * </ul>
     */
    public ResponseEntity<Resource> inlineCached(Duration maxAge) {
        return response(ContentDisposition.inline(), ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(maxAge).cachePublic())
                .eTag(file.getStorageKey()));
    }

    private ResponseEntity<Resource> response(ContentDisposition.Builder disposition) {
        return response(disposition, ResponseEntity.ok());
    }

    private ResponseEntity<Resource> response(ContentDisposition.Builder disposition,
                                              ResponseEntity.BodyBuilder builder) {
        return builder
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(file.getSizeBytes())
                // The filename is encoded (RFC 5987), so a name with quotes or line breaks can't break the header.
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.filename(file.getOriginalFilename(), StandardCharsets.UTF_8).build().toString())
                .body(content);
    }
}
