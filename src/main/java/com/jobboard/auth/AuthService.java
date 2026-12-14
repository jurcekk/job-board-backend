package com.jobboard.auth;

import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.ConflictException;
import com.jobboard.common.error.ForbiddenException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.common.error.UnauthorizedException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.user.User;
import com.jobboard.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;

/**
 * The business rules for accounts. Controllers only translate HTTP to method calls; the decisions
 * (is this email free? how is the password stored?) are made here.
 */
@Service
public class AuthService {

    static final Duration VERIFICATION_LINK_VALID_FOR = Duration.ofHours(24);
    static final Duration RESET_LINK_VALID_FOR = Duration.ofHours(1);

    private final AccountRepository accounts;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final PasswordEncoder passwordEncoder;
    private final AccountTokenService tokens;
    private final ApplicationEventPublisher events;
    private final JwtService jwtService;

    // Constructor injection: Spring passes in the beans this service needs.
    public AuthService(AccountRepository accounts,
                       UserRepository users,
                       CompanyRepository companies,
                       PasswordEncoder passwordEncoder,
                       AccountTokenService tokens,
                       ApplicationEventPublisher events,
                       JwtService jwtService) {
        this.accounts = accounts;
        this.users = users;
        this.companies = companies;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.events = events;
        this.jwtService = jwtService;
    }

    /**
     * @Transactional: all INSERTs (account, user, token) succeed together or not at all. If saving the
     * user fails, the account row is rolled back too, so we never end up with an account without a profile.
     */
    @Transactional
    public Account registerUser(RegisterUserRequest request) {
        Account account = createAccount(request.email(), request.password(), Role.USER);
        users.save(new User(account, request.firstName().trim(), request.lastName().trim()));
        sendVerificationLink(account);
        return account;
    }

    @Transactional
    public Account registerCompany(RegisterCompanyRequest request) {
        Account account = createAccount(request.email(), request.password(), Role.COMPANY);
        companies.save(new Company(account, request.name().trim()));
        sendVerificationLink(account);
        return account;
    }

    /**
     * No save() needed: the account was loaded in this transaction, so JPA notices the change
     * ("dirty checking") and writes the UPDATE when the transaction commits.
     */
    @Transactional
    public void verifyEmail(String token) {
        tokens.use(token, TokenType.EMAIL_VERIFICATION).markEmailVerified();
    }

    /**
     * Sends a new link if the email belongs to an unverified account, and does nothing otherwise.
     * The caller gets the same answer either way, so this endpoint doesn't reveal who is registered.
     */
    @Transactional
    public void resendVerification(String email) {
        accounts.findByEmail(normalizeEmail(email))
                .filter(account -> !account.isEmailVerified())
                .ifPresent(this::sendVerificationLink);
    }

    /**
     * A wrong password and an unknown email get the same answer, so the error doesn't tell who is
     * registered. Only a caller who knows the password learns that the email isn't verified yet.
     * readOnly = true: this transaction only reads, which lets the database and Hibernate skip some work.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Account account = accounts.findByEmail(normalizeEmail(request.email()))
                .filter(candidate -> !candidate.isDeleted())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElseThrow(() -> new UnauthorizedException("Wrong email or password."));
        if (!account.isEmailVerified()) {
            throw new ForbiddenException(
                    "Verify your email address before logging in. If the link has expired, ask for a new one.");
        }
        return new LoginResponse(jwtService.createAccessToken(account), "Bearer", jwtService.validFor().toSeconds());
    }

    /**
     * Note: tokens issued before the change keep working until they expire (at most 1 hour). That is
     * the price of stateless JWTs: the server keeps no list of logins it could cancel.
     */
    @Transactional
    public void changePassword(Long accountId, ChangePasswordRequest request) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new NotFoundException("This account no longer exists."));
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BadRequestException("The current password is wrong.");
        }
        account.changePasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    /** Emails a reset link if the email is registered. The caller gets the same answer either way. */
    @Transactional
    public void forgotPassword(String email) {
        accounts.findByEmail(normalizeEmail(email)).ifPresent(account -> {
            String token = tokens.issue(account, TokenType.PASSWORD_RESET, RESET_LINK_VALID_FOR);
            events.publishEvent(new PasswordResetRequested(account.getId(), account.getEmail(), token));
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Account account = tokens.use(request.token(), TokenType.PASSWORD_RESET);
        account.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        // The link was opened from this inbox, which proves the address as well as a verification link would.
        account.markEmailVerified();
    }

    private Account createAccount(String rawEmail, String password, Role role) {
        String email = normalizeEmail(rawEmail);
        if (accounts.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists.");
        }
        // Never store the password itself: BCrypt turns it into a salted, deliberately slow hash.
        return accounts.save(new Account(email, passwordEncoder.encode(password), role));
    }

    private void sendVerificationLink(Account account) {
        String token = tokens.issue(account, TokenType.EMAIL_VERIFICATION, VERIFICATION_LINK_VALID_FOR);
        // AuthMailer sends the email once this transaction has committed.
        events.publishEvent(new VerificationEmailRequested(account.getId(), account.getEmail(), token));
    }

    /** "Anna@Example.COM" and "anna@example.com" are the same login. */
    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
