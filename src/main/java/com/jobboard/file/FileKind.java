package com.jobboard.file;

import java.util.List;
import java.util.Optional;

/**
 * The kinds of upload we accept, with their size limit and allowed formats.
 * <p>
 * The format is recognized from the file's first bytes (its "magic number"), not from the filename or
 * the Content-Type the client sends: both are just text the client chooses. A file named cv.pdf that is
 * really an HTML page is refused.
 */
public enum FileKind {

    CV("CV", 5 * 1024 * 1024, List.of(Format.PDF)),
    LOGO("logo", 2 * 1024 * 1024, List.of(Format.PNG, Format.JPEG, Format.WEBP));

    private final String label;
    private final long maxBytes;
    private final List<Format> formats;

    FileKind(String label, long maxBytes, List<Format> formats) {
        this.label = label;
        this.maxBytes = maxBytes;
        this.formats = formats;
    }

    public String label() {
        return label;
    }

    public long maxBytes() {
        return maxBytes;
    }

    /** The allowed format these first bytes belong to, if any. */
    Optional<Format> detect(byte[] head) {
        return formats.stream().filter(format -> format.matches(head)).findFirst();
    }

    String allowedFormats() {
        return String.join(", ", formats.stream().map(Format::displayName).toList());
    }

    enum Format {
        PDF("PDF", "application/pdf"),
        PNG("PNG", "image/png"),
        JPEG("JPEG", "image/jpeg"),
        WEBP("WebP", "image/webp");

        private final String displayName;
        private final String contentType;

        Format(String displayName, String contentType) {
            this.displayName = displayName;
            this.contentType = contentType;
        }

        String displayName() {
            return displayName;
        }

        String contentType() {
            return contentType;
        }

        boolean matches(byte[] head) {
            return switch (this) {
                case PDF -> startsWith(head, 0, '%', 'P', 'D', 'F', '-');
                case PNG -> startsWith(head, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
                case JPEG -> startsWith(head, 0, 0xFF, 0xD8, 0xFF);
                case WEBP -> startsWith(head, 0, 'R', 'I', 'F', 'F') && startsWith(head, 8, 'W', 'E', 'B', 'P');
            };
        }

        /** True if the bytes at {@code offset} are exactly {@code expected} (compared as unsigned 0-255). */
        private static boolean startsWith(byte[] head, int offset, int... expected) {
            if (head.length < offset + expected.length) {
                return false;
            }
            for (int i = 0; i < expected.length; i++) {
                if ((head[offset + i] & 0xFF) != expected[i]) {
                    return false;
                }
            }
            return true;
        }
    }
}
