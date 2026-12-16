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
    private final LoginSessionService sessions;
    private final LoginThrottle throttle;

    // Constructor injection: Spring passes in the beans this service needs.
    public AuthService(AccountRepository accounts,
                       UserRepository users,
                       CompanyRepository companies,
                       PasswordEncoder passwordEncoder,
                       AccountTokenService tokens,
                       ApplicationEventPublisher events,
                       LoginSessionService sessions,
                       LoginThrottle throttle) {
        this.accounts = accounts;
        this.users = users;
        this.companies = companies;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.events = events;
        this.sessions = sessions;
        this.throttle = throttle;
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
     * Too many wrong passwords from one address get 429 for a while (see LoginThrottle).
     *
     * @param clientAddress the caller's IP address, for the throttle
     */
    @Transactional
    public LoginSessionService.Tokens login(LoginRequest request, String clientAddress) {
        String email = normalizeEmail(request.email());
        throttle.check(email, clientAddress);
        Account account = accounts.findByEmail(email)
                .filter(candidate -> !candidate.isDeleted())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .orElse(null);
        if (account == null) {
            throttle.failed(email, clientAddress);
            throw new UnauthorizedException("Wrong email or password.");
        }
        throttle.succeeded(email, clientAddress);
        if (!account.isEmailVerified()) {
            throw new ForbiddenException(
                    "Verify your email address before logging in. If the link has expired, ask for a new one.");
        }
        return sessions.start(account);
    }

    @Transactional(readOnly = true)
    public Account account(Long accountId) {
        return accounts.findById(accountId)
                .filter(account -> !account.isDeleted())
                .orElseThrow(() -> new NotFoundException("This account no longer exists."));
    }

    /**
     * Logs out the account's other devices: whoever knew the old password may be logged in somewhere.
     * The login that made the change stays.
     */
    @Transactional
    public void changePassword(Long accountId, Long sessionId, ChangePasswordRequest request) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new NotFoundException("This account no longer exists."));
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BadRequestException("The current password is wrong.");
        }
        account.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        sessions.endAllExcept(accountId, sessionId);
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
        // Someone may have used the old password: every device has to log in with the new one.
        sessions.endAll(account.getId());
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
