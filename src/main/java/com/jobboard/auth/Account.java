package com.jobboard.auth;

import com.jobboard.common.DbTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A login: email + password + role. Maps to the {@code accounts} table.
 * <p>
 * Field names become column names automatically: {@code passwordHash} → {@code password_hash}.
 * The table itself is defined by the Flyway migration, not by these annotations.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // MySQL's AUTO_INCREMENT picks the id
    private Long id;

    private String email;

    private String passwordHash;

    @Enumerated(EnumType.STRING) // store "USER", not the position 0
    private Role role;

    private boolean emailVerified;

    @Column(updatable = false)
    private Instant createdAt;

    private Instant updatedAt;

    private Instant deletedAt;

    /** For JPA only: it creates objects with an empty constructor, then fills the fields. */
    protected Account() {
    }

    public Account(String email, String passwordHash, Role role) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.emailVerified = false;
    }

    /** Called by JPA just before the first INSERT. */
    @PrePersist
    void onCreate() {
        Instant now = DbTime.now();
        createdAt = now;
        updatedAt = now;
    }

    /** Called by JPA just before every UPDATE. */
    @PreUpdate
    void onUpdate() {
        updatedAt = DbTime.now();
    }

    public void markEmailVerified() {
        this.emailVerified = true;
    }

    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    /**
     * Closes the account for good but keeps the row (companies: their jobs and applications point to it).
     * The placeholder has no "@": every request that takes an email checks it is a valid address, so
     * nobody can register it or ask for a reset link to it, and the real address is free to register again.
     * Without a password hash no password matches.
     */
    public void markDeleted(Instant now) {
        email = "deleted-" + id;
        passwordHash = null;
        deletedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
