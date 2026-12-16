package com.jobboard.file;

import com.jobboard.common.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A plain unit test: JUnit's @TempDir gives each test a fresh, empty folder and deletes it afterwards. */
class LocalStorageServiceTests {

    @TempDir
    Path folder;

    private LocalStorageService storage;

    @BeforeEach
    void setUp() {
        AppProperties app = new AppProperties("http://localhost", "test@example.com",
                new AppProperties.Jwt("x".repeat(32), Duration.ofHours(1)),
                new AppProperties.Storage(folder.toString()),
                new AppProperties.Session(Duration.ofDays(30), false));
        storage = new LocalStorageService(app);
    }

    @Test
    void storesLoadsAndDeletes() throws Exception {
        storage.store("abc", new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)));

        assertThat(Files.readString(folder.resolve("abc"))).isEqualTo("hello");
        assertThat(storage.load("abc").getContentAsString(StandardCharsets.UTF_8)).isEqualTo("hello");

        storage.delete("abc");
        assertThat(folder.resolve("abc")).doesNotExist();
        storage.delete("abc"); // deleting twice is fine
    }

    @Test
    void refusesKeysThatWouldLeaveTheFolder() {
        assertThatThrownBy(() -> storage.store("../escape", new ByteArrayInputStream(new byte[]{1})))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.load("sub/../../escape")).isInstanceOf(IllegalArgumentException.class);
        assertThat(folder.getParent().resolve("escape")).doesNotExist();
    }

    @Test
    void createsTheFolderIfMissing() {
        Path missing = folder.resolve("a/b");
        new LocalStorageService(new AppProperties("http://localhost", "test@example.com",
                new AppProperties.Jwt("x".repeat(32), Duration.ofHours(1)),
                new AppProperties.Storage(missing.toString()),
                new AppProperties.Session(Duration.ofDays(30), false)));

        assertThat(missing).isDirectory();
    }
}
