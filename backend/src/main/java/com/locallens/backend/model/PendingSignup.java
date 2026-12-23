package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

// a sign-up waiting for the emailed code. No toString on purpose: hashes must never reach a log.
@Entity
@Getter
@Setter
@Table(name = "pending_signups")
public class PendingSignup {

    @Id
    @Column(name = "email")
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    private String city;

    @Column(name = "code_hash", nullable = false)
    private String codeHash;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    private int attempts = 0;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "send_count")
    private Integer sendCount = 0;

    @Column(name = "window_started_at")
    private LocalDateTime windowStartedAt;
}