package com.locallens.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class EmailChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(EmailChannel.class);

    @Autowired
    private JavaMailSender mailSender;

    // MAIL_FROM = a sender address verified with your email provider (empty = use the login address)
    @Value("${app.mail.from:}")
    private String configuredFrom;

    @Value("${spring.mail.username:}")
    private String username;

    @Override
    public String name() {
        return "email";
    }

    private String from() {
        return configuredFrom != null && !configuredFrom.isBlank() ? configuredFrom : username;
    }

    // never logs the message text (it may contain a code); only whether it worked
    @Override
    public boolean send(String recipient, String subject, String body) {
        if (from() == null || from().isBlank()) {
            log.warn("EMAIL not sent: MAIL_USERNAME / MAIL_FROM are not configured");
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from());
            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            return true;
        } catch (Exception e) {
            log.warn("EMAIL could not be sent ({})", e.getClass().getSimpleName());
            return false;
        }
    }
}