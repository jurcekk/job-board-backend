package com.jobboard.file;

import com.jobboard.common.DbTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** What we know about an uploaded file. The bytes themselves are in the {@link StorageService}. */
@Entity
@Table(name = "stored_files")
public class StoredFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Just the id, not a relation: nothing here needs the Account object. */
    private Long ownerAccountId;

    @Column(updatable = false)
    private String storageKey;

    /** Only for display and as the download name; never used as a path. */
    private String originalFilename;

    private String contentType;

    private long sizeBytes;

    @Column(updatable = false)
    private Instant createdAt;

    protected StoredFile() {
    }

    public StoredFile(Long ownerAccountId, String storageKey, String originalFilename, String contentType,
                      long sizeBytes) {
        this.ownerAccountId = ownerAccountId;
        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
    }

    @PrePersist
    void onCreate() {
        createdAt = DbTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerAccountId() {
        return ownerAccountId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
