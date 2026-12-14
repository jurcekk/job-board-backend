package com.jobboard.file;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

/**
 * Checks uploads and keeps the database and the storage in step. They can't share one transaction (a
 * folder knows nothing about MySQL), so this class uses transaction hooks:
 * <ul>
 *   <li>store: the bytes are written right away; if the transaction then rolls back, they are deleted again.</li>
 *   <li>delete: the row goes now; the bytes only after the commit, so a rollback never loses a file
 *       whose row still exists.</li>
 * </ul>
 */
@Service
public class FileService {

    /** Enough bytes to recognize every format in {@link FileKind}. */
    private static final int HEAD_BYTES = 12;

    private final StoredFileRepository files;
    private final StorageService storage;

    public FileService(StoredFileRepository files, StorageService storage) {
        this.files = files;
        this.storage = storage;
    }

    @Transactional
    public StoredFile store(Long ownerAccountId, MultipartFile upload, FileKind kind) {
        if (upload.isEmpty()) {
            throw new FileRejectedException(HttpStatus.BAD_REQUEST, "The file is empty.");
        }
        if (upload.getSize() > kind.maxBytes()) {
            throw new FileRejectedException(HttpStatus.CONTENT_TOO_LARGE,
                    "The " + kind.label() + " can be at most " + kind.maxBytes() / (1024 * 1024) + " MB.");
        }
        FileKind.Format format = kind.detect(readHead(upload))
                .orElseThrow(() -> new FileRejectedException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "The " + kind.label() + " must be a " + kind.allowedFormats() + " file."));

        String key = UUID.randomUUID().toString();
        storage.store(key, inputStream(upload));
        runAfterRollback(() -> storage.delete(key));

        return files.save(new StoredFile(ownerAccountId, key, cleanFilename(upload.getOriginalFilename(), kind),
                format.contentType(), upload.getSize()));
    }

    @Transactional
    public void delete(StoredFile file) {
        files.delete(file);
        String key = file.getStorageKey();
        runAfterCommit(() -> storage.delete(key));
    }

    /** Every file an account uploaded (a user's CVs, a company's logo). */
    @Transactional(readOnly = true)
    public List<StoredFile> ownedBy(Long accountId) {
        return files.findAllByOwnerAccountId(accountId);
    }

    public FileDownload download(StoredFile file) {
        return new FileDownload(file, storage.load(file.getStorageKey()));
    }

    /**
     * The client's filename is only kept for display. Browsers may send a whole path
     * ("C:\Users\anna\cv.pdf"), so only the last part is kept, without control characters.
     */
    static String cleanFilename(String original, FileKind kind) {
        String name = StringUtils.getFilename(StringUtils.cleanPath(original == null ? "" : original));
        name = name == null ? "" : name.replaceAll("[\\p{Cntrl}\"]", "").strip();
        if (name.isEmpty()) {
            return kind == FileKind.CV ? "cv.pdf" : "logo";
        }
        return name.length() <= 255 ? name : name.substring(name.length() - 255); // keep the extension
    }

    private static byte[] readHead(MultipartFile upload) {
        try (InputStream in = upload.getInputStream()) {
            return in.readNBytes(HEAD_BYTES);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InputStream inputStream(MultipartFile upload) {
        try {
            return upload.getInputStream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void runAfterRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }

    private static void runAfterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
