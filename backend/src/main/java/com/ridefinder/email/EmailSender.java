package com.ridefinder.email;

/** Delivery channel for transactional email. */
public interface EmailSender {
    String providerName();

    void send(String to, String subject, String text) throws Exception;
}
