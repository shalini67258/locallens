package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;

// one row per person who flagged a report (a person can flag a report only once)
@Entity
@Data
@Table(
    name = "report_flags",
    uniqueConstraints = @UniqueConstraint(columnNames = {"post_id", "flagger_email"})
)
public class ReportFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "flagger_email", nullable = false)
    private String flaggerEmail;

    @Column(nullable = false)
    private String reason;

    @Column(length = 200)
    private String note;

    // OPEN = waiting for an admin, DISMISSED = an admin decided the report is fine
    @Column(nullable = false)
    private String status = "OPEN";

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}