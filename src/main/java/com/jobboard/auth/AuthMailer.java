package com.jobboard.auth;

import com.jobboard.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;

/**
 * Writes and sends the emails of the sign-up and password flows. In dev they all land in Mailpit: http://localhost:8025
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
        send(event.accountId(), event.email(), "Confirm your email address", """
                Welcome to Job Board!

                Confirm your email address by opening this link within %s:
                %s/verify-email?token=%s

                If you didn't create an account, you can ignore this email.
                """.formatted(inWords(AuthService.VERIFICATION_LINK_VALID_FOR), app.frontendUrl(), event.token()));
    }

    @TransactionalEventListener
    void sendPasswordResetEmail(PasswordResetRequested event) {
        send(event.accountId(), event.email(), "Reset your password", """
                Someone asked to reset the password of your Job Board account.

                Choose a new password by opening this link within %s:
                %s/reset-password?token=%s

                If it wasn't you, ignore this email: your password stays the same.
                """.formatted(inWords(AuthService.RESET_LINK_VALID_FOR), app.frontendUrl(), event.token()));
    }

    private void send(Long accountId, String to, String subject, String text) {
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(app.mailFrom());
        email.setTo(to);
        email.setSubject(subject);
        email.setText(text);
        try {
            mailSender.send(email);
        } catch (MailException e) {
            // The data is already saved; the user can ask for a new link. We log the account id,
            // not the email address: logs shouldn't collect personal data.
            log.warn("Could not send \"{}\" to account {}: {}", subject, accountId, e.getMessage());
        }
    }

    /** "1 hour", "24 hours". */
    private static String inWords(Duration duration) {
        long hours = duration.toHours();
        return hours == 1 ? "1 hour" : hours + " hours";
    }
}
