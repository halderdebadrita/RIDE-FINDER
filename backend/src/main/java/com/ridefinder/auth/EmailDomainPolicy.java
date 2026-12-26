package com.ridefinder.auth;

import com.ridefinder.common.AppProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Restricts registration to configured institutional domains. A matching domain only proves the person controls
 * an SRM mailbox (after verification); it does not prove current enrolment. The {@code verification_level} column
 * leaves room for a later institution-backed check (INSTITUTION_VERIFIED), granted today by admins.
 */
@Component
public class EmailDomainPolicy {
    private final List<String> allowed;

    public EmailDomainPolicy(AppProperties props) {
        this.allowed = props.security().allowedEmailDomains().stream()
                .map(d -> d.trim().toLowerCase(Locale.ROOT)).filter(d -> !d.isEmpty()).toList();
    }

    public boolean isAllowed(String email) {
        if (email == null) return false;
        String e = email.trim().toLowerCase(Locale.ROOT);
        int at = e.lastIndexOf('@');
        if (at <= 0 || at == e.length() - 1) return false;
        String domain = e.substring(at + 1);
        return allowed.stream().anyMatch(d -> domain.equals(d));
    }

    public List<String> allowedDomains() {
        return allowed;
    }
}
