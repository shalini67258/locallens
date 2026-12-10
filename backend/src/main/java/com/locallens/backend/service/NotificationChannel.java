package com.locallens.backend.service;

// A way to reach a person. Email exists today; an SMS provider would be a second
// implementation of this interface, and nothing else would need to change.
public interface NotificationChannel {

    String name();

    // returns true only if the message was handed over successfully
    boolean send(String recipient, String subject, String body);
}