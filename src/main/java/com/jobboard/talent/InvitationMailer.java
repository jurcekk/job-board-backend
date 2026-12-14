package com.jobboard.talent;

import com.jobboard.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Emails the candidate after the invitation is saved, the same way AuthMailer sends its links. */
@Component
class InvitationMailer {

    private static final Logger log = LoggerFactory.getLogger(InvitationMailer.class);

    private final MailSender mailSender;
    private final AppProperties app;

    InvitationMailer(MailSender mailSender, AppProperties app) {
        this.mailSender = mailSender;
        this.app = app;
    }

    @TransactionalEventListener
    void sendInvitation(InvitationSent event) {
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(app.mailFrom());
        email.setTo(event.email());
        email.setSubject(event.companyName() + " invites you to apply");
        email.setText("""
                %s found your profile on Job Board and invites you to apply for:

                %s
                %s/jobs/%d
                %s
                Your name and contact details stay hidden from %s unless you apply.
                You can also decline the invitation in your account.
                """.formatted(event.companyName(), event.jobTitle(), app.frontendUrl(), event.jobId(),
                event.message() == null ? "" : "\nTheir message:\n" + event.message() + "\n",
                event.companyName()));
        try {
            mailSender.send(email);
        } catch (MailException e) {
            // The invitation is saved and shows in the candidate's account anyway.
            log.warn("Could not send an invitation email to user {}: {}", event.userId(), e.getMessage());
        }
    }
}
