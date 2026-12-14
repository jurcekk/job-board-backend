package com.jobboard.file;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class FileRulesTests {

    private static final byte[] PNG_HEAD = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Test
    void recognizesFormatsByTheirFirstBytes() {
        assertThat(FileKind.CV.detect("%PDF-1.7 rest".getBytes(StandardCharsets.US_ASCII))).hasValue(FileKind.Format.PDF);
        assertThat(FileKind.LOGO.detect(PNG_HEAD)).hasValue(FileKind.Format.PNG);
        assertThat(FileKind.LOGO.detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).hasValue(FileKind.Format.JPEG);
        assertThat(FileKind.LOGO.detect("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII))).hasValue(FileKind.Format.WEBP);
    }

    @Test
    void eachKindOnlyAcceptsItsOwnFormats() {
        assertThat(FileKind.CV.detect(PNG_HEAD)).isEmpty();
        assertThat(FileKind.LOGO.detect("%PDF-1.7".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(FileKind.CV.detect("<html>".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(FileKind.CV.detect(new byte[0])).isEmpty();
    }

    @Test
    void keepsOnlyTheNameFromAClientFilename() {
        assertThat(FileService.cleanFilename("C:\\Users\\anna\\My CV.pdf", FileKind.CV)).isEqualTo("My CV.pdf");
        assertThat(FileService.cleanFilename("../../etc/passwd", FileKind.CV)).isEqualTo("passwd");
        assertThat(FileService.cleanFilename("cv\".pdf\n", FileKind.CV)).isEqualTo("cv.pdf");
        assertThat(FileService.cleanFilename("", FileKind.CV)).isEqualTo("cv.pdf");
        assertThat(FileService.cleanFilename(null, FileKind.LOGO)).isEqualTo("logo");
        assertThat(FileService.cleanFilename("a".repeat(300) + ".pdf", FileKind.CV)).hasSize(255).endsWith(".pdf");
    }
}
