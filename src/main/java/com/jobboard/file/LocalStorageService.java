package com.jobboard.file;

import com.jobboard.common.AppProperties;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Keeps files in a folder on this machine ({@code app.storage.root}), one file per key. */
@Service
public class LocalStorageService implements StorageService {

    private final Path root;

    public LocalStorageService(AppProperties app) {
        this.root = Path.of(app.storage().root()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't create the upload folder " + root, e);
        }
    }

    @Override
    public void store(String key, InputStream content) {
        try (content) {
            Files.copy(content, pathOf(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Can't store file " + key, e);
        }
    }

    @Override
    public Resource load(String key) {
        return new FileSystemResource(pathOf(key));
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(pathOf(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Can't delete file " + key, e);
        }
    }

    /**
     * Defense in depth: our keys are UUIDs, but if a bad key ever got here (say "../../secret"), the
     * resolved path would leave the upload folder, and we refuse instead of touching it.
     */
    private Path pathOf(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.getParent().equals(root)) {
            throw new IllegalArgumentException("Invalid storage key: " + key);
        }
        return path;
    }
}
