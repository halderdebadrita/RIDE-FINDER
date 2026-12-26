package com.ridefinder.dev;

import com.ridefinder.email.EmailOutboxRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * DEVELOPMENT ONLY. Lets developers read emails that were logged instead of sent (verification and reset links).
 * Exists only when {@code app.dev.outbox=true} (set in the local profile) and never under the prod profile.
 */
@RestController
@RequestMapping("/api/v1/dev")
@Profile("!prod")
@ConditionalOnProperty(name = "app.dev.outbox", havingValue = "true")
@Tag(name = "Development")
public class DevOutboxController {
    private final EmailOutboxRepository outbox;

    public DevOutboxController(EmailOutboxRepository outbox) {
        this.outbox = outbox;
    }

    public record OutboxDto(String to, String subject, String body, String status, Instant createdAt) {}

    @GetMapping("/outbox")
    public List<OutboxDto> outbox(@RequestParam String email) {
        return outbox.latestFor(email).stream()
                .map(e -> new OutboxDto(e.getToEmail(), e.getSubject(), e.getBodyText(), e.getStatus(), e.getCreatedAt()))
                .toList();
    }
}
