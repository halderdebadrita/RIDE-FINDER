package com.ridefinder.email;

import com.ridefinder.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Configuration
public class EmailConfig {
    private static final Logger log = LoggerFactory.getLogger(EmailConfig.class);

    /**
     * Uses Resend only when explicitly configured with an API key. Otherwise emails are logged and kept in the
     * {@code email_outbox} table so the verification flow can be exercised locally without sending real mail.
     */
    @Bean
    EmailSender emailSender(AppProperties props, RestClient.Builder builder) {
        AppProperties.Email cfg = props.email();
        if ("resend".equalsIgnoreCase(cfg.provider()) && cfg.resendApiKey() != null && !cfg.resendApiKey().isBlank()) {
            RestClient client = builder.baseUrl("https://api.resend.com")
                    .defaultHeader("Authorization", "Bearer " + cfg.resendApiKey()).build();
            log.info("Email provider: Resend");
            return new EmailSender() {
                public String providerName() { return "resend"; }

                public void send(String to, String subject, String text) {
                    client.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("from", cfg.from(), "to", List.of(to), "subject", subject, "text", text))
                            .retrieve().toBodilessEntity();
                }
            };
        }
        log.info("Email provider: log-only (no RESEND_API_KEY). Messages are stored in email_outbox.");
        return new EmailSender() {
            public String providerName() { return "log"; }

            public void send(String to, String subject, String text) {
                log.info("[email:log] to={} subject={}", to, subject);
            }
        };
    }
}
