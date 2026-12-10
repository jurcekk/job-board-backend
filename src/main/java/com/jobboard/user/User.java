package com.jobboard.user;

import com.jobboard.auth.Account;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * A job seeker's profile. Maps to {@code users}; one per USER account.
 * More profile fields (headline, skills, ...) arrive in M2.
 */
@Entity
@Table(name = "users")
public class User {

    /** Same value as the account's id: @MapsId copies it from {@link #account} when saving. */
    @Id
    private Long accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    private String firstName;

    private String lastName;

    protected User() {
    }

    public User(Account account, String firstName, String lastName) {
        this.account = account;
        this.firstName = firstName;
        this.lastName = lastName;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }
}
