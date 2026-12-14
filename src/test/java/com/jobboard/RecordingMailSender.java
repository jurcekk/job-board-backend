package com.jobboard;

import org.springframework.mail.MailSendException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A stand-in for the real mail sender in API tests (a "fake"): it keeps the emails in a list
 * instead of sending them, so tests can read them. Spring Boot only creates its own mail sender
 * when the app has none, so importing this class as a bean replaces it.
 */
public class RecordingMailSender implements MailSender {

    private final List<SimpleMailMessage> sent = new CopyOnWriteArrayList<>();
    private volatile boolean down;

    @Override
    public void send(SimpleMailMessage... messages) {
        if (down) {
            throw new MailSendException("The mail server is down (simulated by the test)");
        }
        sent.addAll(Arrays.asList(messages));
    }

    /** The emails sent to this address, oldest first. */
    public List<SimpleMailMessage> sentTo(String email) {
        return sent.stream()
                .filter(message -> Arrays.asList(message.getTo()).contains(email))
                .toList();
    }

    /** From now on, every send fails like an unreachable mail server. */
    public void goDown() {
        down = true;
    }

    public void comeBackUp() {
        down = false;
    }

    void reset() {
        sent.clear();
        down = false;
    }
}
