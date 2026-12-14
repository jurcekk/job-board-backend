package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Writes and sends the emails of the sign-up flow. In dev they all land in Mailpit: http://localhost:8025
 * <p>
 * @TransactionalEventListener: this runs only after the transaction that published the event has
 * committed. So we never email a link whose token was rolled back, and a slow mail server doesn't keep
 * a database transaction open. It still runs right away, in the same request (emails are synchronous
 * in the MVP).
 */
@Component
class AuthMailer {

    private static final Logger log = LoggerFactory.getLogger(AuthMailer.class);

    private final MailSender mailSender;
    private final AppProperties app;

    AuthMailer(MailSender mailSender, AppProperties app) {
        this.mailSender = mailSender;
        this.app = app;
    }

    @TransactionalEventListener
    void sendVerificationEmail(VerificationEmailRequested event) {
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(app.mailFrom());
        email.setTo(event.email());
        email.setSubject("Confirm your email address");
        email.setText("""
                Welcome to Job Board!

                Confirm your email address by opening this link within %d hours:
                %s/verify-email?token=%s

                If you didn't create an account, you can ignore this email.
                """.formatted(AuthService.VERIFICATION_LINK_VALID_FOR.toHours(), app.frontendUrl(), event.token()));
        try {
            mailSender.send(email);
        } catch (MailException e) {
            // The account is already saved; the user can ask for a new link. We log the account id,
            // not the email address: logs shouldn't collect personal data.
            log.warn("Could not send the verification email for account {}: {}", event.accountId(), e.getMessage());
        }
    }
}
