package com.jobboard.company;

import com.jobboard.auth.Account;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * A company's profile. Maps to {@code companies}; one per COMPANY account.
 * Description, country, logo, ... arrive in M2 and M3.
 */
@Entity
@Table(name = "companies")
public class Company {

    @Id
    private Long accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    private String name;

    protected Company() {
    }

    public Company(Account account, String name) {
        this.account = account;
        this.name = name;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public String getName() {
        return name;
    }
}
