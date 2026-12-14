package com.jobboard.auth;

import com.jobboard.common.error.ConflictException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.user.User;
import com.jobboard.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * The business rules for accounts. Controllers only translate HTTP to method calls; the decisions
 * (is this email free? how is the password stored?) are made here.
 */
@Service
public class AuthService {

    private final AccountRepository accounts;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final PasswordEncoder passwordEncoder;

    // Constructor injection: Spring passes in the beans this service needs.
    public AuthService(AccountRepository accounts,
                       UserRepository users,
                       CompanyRepository companies,
                       PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.users = users;
        this.companies = companies;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * @Transactional: both INSERTs (account + user) succeed together or not at all. If saving the user
     * fails, the account row is rolled back too, so we never end up with an account without a profile.
     */
    @Transactional
    public Account registerUser(RegisterUserRequest request) {
        Account account = createAccount(request.email(), request.password(), Role.USER);
        users.save(new User(account, request.firstName().trim(), request.lastName().trim()));
        return account;
    }

    @Transactional
    public Account registerCompany(RegisterCompanyRequest request) {
        Account account = createAccount(request.email(), request.password(), Role.COMPANY);
        companies.save(new Company(account, request.name().trim()));
        return account;
    }

    private Account createAccount(String rawEmail, String password, Role role) {
        String email = normalizeEmail(rawEmail);
        if (accounts.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists.");
        }
        // Never store the password itself: BCrypt turns it into a salted, deliberately slow hash.
        return accounts.save(new Account(email, passwordEncoder.encode(password), role));
    }

    /** "Anna@Example.COM" and "anna@example.com" are the same login. */
    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
