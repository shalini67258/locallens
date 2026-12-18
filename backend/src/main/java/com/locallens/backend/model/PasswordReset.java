package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

// a forgot-password request waiting for the emailed code
@Entity
@Data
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
}