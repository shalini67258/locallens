package com.locallens.backend.service;

import java.time.Duration;

import org.springframework.stereotype.Component;

import com.locallens.backend.model.Post;

// How long can two reports be apart and still be the SAME incident?
@Component
public class IncidentPolicy {

    public static final long MOMENTARY_HOURS = 6;
    public static final long SHORT_HOURS = 24;
    public static final long ONGOING_HOURS = 240;

    // the window for one report: from its AI "how long does this last" label, else the category default
    public long windowHours(Post post) {
        String persistence = post.getPersistence();
        if ("Momentary".equals(persistence)) return MOMENTARY_HOURS;
        if ("Short".equals(persistence)) return SHORT_HOURS;
        if ("Ongoing".equals(persistence)) return ONGOING_HOURS;
        return categoryDefaultHours(post.getCategory());
    }

    public long categoryDefaultHours(String category) {
        if (category == null) return SHORT_HOURS;
        return switch (category) {
            case "Emergency", "Traffic" -> 6;
            case "Theft", "Flood", "Power Cut" -> 24;
            case "Water" -> 48;
            case "Event" -> 72;
            case "Health", "General" -> 168;
            case "Road Issue" -> ONGOING_HOURS;
            default -> SHORT_HOURS;
        };
    }

    public long maxWindowHours() {
        return ONGOING_HOURS;
    }

    // two reports may be grouped only if they are close enough for BOTH of them (the shorter window wins)
    public boolean withinWindow(Post a, Post b) {
        if (a.getCreatedAt() == null || b.getCreatedAt() == null) return false;
        long minutesApart = Math.abs(Duration.between(a.getCreatedAt(), b.getCreatedAt()).toMinutes());
        long allowedMinutes = Math.min(windowHours(a), windowHours(b)) * 60;
        return minutesApart <= allowedMinutes;
    }
}