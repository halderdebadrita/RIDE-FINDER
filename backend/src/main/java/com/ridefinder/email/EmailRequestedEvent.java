package com.ridefinder.email;

/** Published inside a transaction; the email is sent only after that transaction commits. */
public record EmailRequestedEvent(String to, String subject, String text) {
}
