package com.jobboard.file;

import java.time.Instant;

/** What a client sees about an uploaded file: never the storage key or where it lives. */
public record FileInfo(String filename, String contentType, long sizeBytes, Instant uploadedAt) {

    public static FileInfo of(StoredFile file) {
        return file == null ? null
                : new FileInfo(file.getOriginalFilename(), file.getContentType(), file.getSizeBytes(), file.getCreatedAt());
    }
}
