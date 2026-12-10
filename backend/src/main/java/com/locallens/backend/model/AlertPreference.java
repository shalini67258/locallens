package com.locallens.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Data
@Table(name = "alert_preferences")
public class AlertPreference {

    @Id
    @Column(name = "user_email")
    private String userEmail;

    // alerts are ON unless the user switches them off
    @Column(nullable = false)
    private boolean enabled = true;
}