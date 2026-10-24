package com.locallens.backend.model;

<<<<<<< HEAD
import jakarta.persistence.*;
=======
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
import lombok.Data;

@Entity
@Data
@Table(name = "post_verifications")
public class PostVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    // "confirm" or "deny"
    @Column(nullable = false)
    private String action;
}