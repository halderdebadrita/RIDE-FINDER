package com.ridefinder.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends email and records every attempt in the outbox. Failures never break the calling business flow.
 * Callers invoke this after their transaction commits (see notification and auth flows).
 */
@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final EmailSender sender;
    private final EmailOutboxRepository outbox;

    public EmailService(EmailSender sender, EmailOutboxRepository outbox) {
        this.sender = sender;
        this.outbox = outbox;
    }

    /** Runs in its own transaction so it can be called from after-commit listeners. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(String to, String subject, String text) {
        EmailOutbox row = new EmailOutbox();
        row.setToEmail(to);
        row.setSubject(subject);
        row.setBodyText(text);
        row.setProvider(sender.providerName());
        try {
            sender.send(to, subject, text);
            row.setStatus("log".equals(sender.providerName()) ? "LOGGED" : "SENT");
        } catch (Exception e) {
            log.warn("Email delivery failed to {}: {}", to, e.getMessage());
            row.setStatus("FAILED");
            row.setError(e.getMessage() == null ? "error" : e.getMessage().substring(0, Math.min(500, e.getMessage().length())));
        }
        outbox.save(row);
    }

    public boolean isLogOnly() {
        return "log".equals(sender.providerName());
    }
}
