package com.jobboard.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One login on one browser or device. Maps to {@code login_sessions}.
 * <p>
 * The access token (15 minutes) is a JWT that points here with its "sid" claim. The refresh token (30 days)
 * is a random string that only this row knows, by its hash. Each renewal swaps the refresh token for a new
 * one and keeps the old hash in {@code previousTokenHash}: if that old token ever comes back, someone has a
 * copy of it, and {@link LoginSessionService} ends the login.
 */
@Entity
@Table(name = "login_sessions")
public class LoginSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    private String refreshTokenHash;

    private String previousTokenHash;

    /** When the refresh token stops working: 30 days after the last renewal. */
    private Instant expiresAt;

    @Column(updatable = false)
    private Instant createdAt;

    private Instant lastUsedAt;

    /** Set by logging out, a password change or reset, or a copied refresh token. */
    private Instant endedAt;

    protected LoginSession() {
    }

    public LoginSession(Account account, String refreshTokenHash, Instant now, Instant expiresAt) {
        this.account = account;
        this.refreshTokenHash = refreshTokenHash;
        this.createdAt = now;
        this.lastUsedAt = now;
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(Instant now) {
        return endedAt == null && now.isBefore(expiresAt);
    }

    /** A renewal: the new refresh token replaces the current one, which is kept to recognise it if it returns. */
    public void rotate(String newTokenHash, Instant now, Instant newExpiresAt) {
        previousTokenHash = refreshTokenHash;
        refreshTokenHash = newTokenHash;
        lastUsedAt = now;
        expiresAt = newExpiresAt;
    }

    public void end(Instant now) {
        if (endedAt == null) {
            endedAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public Account getAccount() {
        return account;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
