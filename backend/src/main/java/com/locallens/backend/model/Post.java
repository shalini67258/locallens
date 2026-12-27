package com.locallens.backend.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Data;

@Entity
@Data
@Table(name = "posts")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String area;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false, length = 500)
    private String content;

    private String emoji;
    private String color;

    @Column(name = "posted_by")
    private String postedBy;

    @Column(name = "credibility")
    private String credibility = "Unverified";

    @Column(name = "severity")
    private String severity = "Unrated";

    // AI's estimate of how long this kind of problem lasts:
    // "Momentary", "Short" or "Ongoing" (null = unknown, the category default is used)
    @Column(name = "persistence")
    private String persistence;

    @Column(name = "confirmed_count")
    private int confirmedCount = 0;

    @Column(name = "denied_count")
    private int deniedCount = 0;

    // ---------- where the incident is (found from the place text, rounded to about 100 m) ----------
    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "geocode_attempts")
    private Integer geocodeAttempts = 0;

    // ---------- photo evidence ----------
    @Column(name = "image_url", length = 500)
    private String imageUrl;

    // "camera" = captured live in the app, "gallery" = uploaded from files
    @Column(name = "image_source")
    private String imageSource;

    // "Clear", "Blurry", "Too small", "Unknown"
    @Column(name = "image_clarity")
    private String imageClarity;

    @Column(name = "image_sharpness")
    private Integer imageSharpness;

    // SHA-256 of the file, used to catch the same photo reused in different reports
    @Column(name = "image_hash", length = 64)
    private String imageHash;

    // "Verified", "Likely Real", "Unverified", "Warning"
    @Column(name = "image_verdict")
    private String imageVerdict;

    // reasons behind the verdict, separated by " | "
    @Column(name = "image_notes", length = 600)
    private String imageNotes;

    @Column(columnDefinition = "integer default 0")
    private Integer upvotes = 0;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Transient
    private int similarCount = 0;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}