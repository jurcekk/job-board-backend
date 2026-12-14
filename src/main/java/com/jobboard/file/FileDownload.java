package com.jobboard.file;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/**
 * A file on its way to a client: what we know about it, plus its content as a Resource. Spring streams a
 * Resource to the response in small chunks, so a 5 MB CV never has to sit in memory as one byte array.
 */
public record FileDownload(StoredFile file, Resource content) {

    /** "Save as": the browser downloads it under its original name. */
    public ResponseEntity<Resource> asAttachment() {
        return response(ContentDisposition.attachment());
    }

    /** "Show it": for images such as logos, displayed directly in the page. */
    public ResponseEntity<Resource> inline() {
        return response(ContentDisposition.inline());
    }

    private ResponseEntity<Resource> response(ContentDisposition.Builder disposition) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(file.getSizeBytes())
                // The filename is encoded (RFC 5987), so a name with quotes or line breaks can't break the header.
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition.filename(file.getOriginalFilename(), StandardCharsets.UTF_8).build().toString())
                .body(content);
    }
}
