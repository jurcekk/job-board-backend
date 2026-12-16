package com.jobboard.deletion;

import com.jobboard.application.JobApplicationRepository;
import com.jobboard.auth.Account;
import com.jobboard.auth.AccountRepository;
import com.jobboard.auth.AccountTokenRepository;
import com.jobboard.auth.LoginSessionService;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.file.FileService;
import com.jobboard.file.StoredFile;
import com.jobboard.job.JobPostingRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Deletes an account. This package sits on top of all the others (it uses accounts, companies, jobs,
 * applications and files) and nothing depends on it, so no package cycle appears.
 */
@Service
public class AccountDeletionService {

    private final AccountRepository accounts;
    private final AccountTokenRepository tokens;
    private final LoginSessionService sessions;
    private final CompanyRepository companies;
    private final JobPostingRepository jobs;
    private final JobApplicationRepository applications;
    private final FileService fileService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AccountDeletionService(AccountRepository accounts, AccountTokenRepository tokens,
                                  LoginSessionService sessions, CompanyRepository companies, JobPostingRepository jobs,
                                  JobApplicationRepository applications, FileService fileService,
                                  PasswordEncoder passwordEncoder, Clock clock) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.sessions = sessions;
        this.companies = companies;
        this.jobs = jobs;
        this.applications = applications;
        this.fileService = fileService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public void delete(Long accountId, String password) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new NotFoundException("This account no longer exists."));
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new BadRequestException("The password is wrong.");
        }
        switch (account.getRole()) {
            case USER -> eraseUser(account);
            case COMPANY -> closeCompany(account);
        }
    }

    /**
     * A hard delete ("right to be forgotten"). Deleting the accounts row makes MySQL delete everything
     * that hangs off it (ON DELETE CASCADE): the profile, experience, education, skills, saved jobs,
     * invitations and login links. Two things are done by hand first:
     * <ul>
     *   <li>Applications. An application points to its CV with a foreign key that has no ON DELETE, so
     *       MySQL refuses to delete a CV that an application still uses. Both would go in the same cascade,
     *       but MySQL doesn't promise in which order, so we delete the applications ourselves, first.</li>
     *   <li>Files. A database row is undone by a rollback, but bytes on disk aren't. FileService deletes
     *       the row now and the bytes only after the commit.</li>
     * </ul>
     */
    private void eraseUser(Account account) {
        applications.deleteAllOfUser(account.getId());
        fileService.ownedBy(account.getId()).forEach(fileService::delete);
        accounts.delete(account);
    }

    /**
     * A soft delete. Jobs and applications point to the company and must keep working for applicants
     * ("Job removed", with the company name), so the rows stay and only become unusable.
     */
    private void closeCompany(Account account) {
        Instant now = clock.instant();
        Company company = companies.findById(account.getId())
                .orElseThrow(() -> new NotFoundException("This company no longer exists."));
        StoredFile logo = company.markDeleted(now);
        if (logo != null) {
            fileService.delete(logo);
        }
        jobs.findAllByCompanyAccountIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(account.getId())
                .forEach(job -> job.delete(now));
        // An unused reset link could otherwise set a new password on the closed account.
        tokens.deleteAllOfAccount(account.getId());
        sessions.endAll(account.getId());
        account.markDeleted(now);
    }
}
