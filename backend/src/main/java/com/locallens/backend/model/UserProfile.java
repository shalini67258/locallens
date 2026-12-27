package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

// the public-profile settings of one member (the email is the key and is never sent to the browser)
@Entity
@Getter
@Setter
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @Column(name = "email")
    private String email;

    @Column(name = "batch_year")
    private Integer batchYear;

    @Column(name = "show_batch")
    private boolean showBatch = true;

    @Column(name = "show_full_name")
    private boolean showFullName = false;

    // email me a summary when I arrive in a new city (null means "on")
    @Column(name = "arrival_emails")
    private Boolean arrivalEmails;

    @Column(name = "registered_at")
    private LocalDateTime registeredAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public boolean wantsArrivalEmails() {
        return arrivalEmails == null || arrivalEmails;
    }
}