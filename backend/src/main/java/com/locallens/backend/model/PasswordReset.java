package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

// a forgot-password request waiting for the emailed code
@Entity
@Getter
@Setter
@Table(name = "password_resets")
public class PasswordReset {

    @Id
    @Column(name = "email")
    private String email;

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