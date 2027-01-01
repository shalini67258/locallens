package com.locallens.backend.service;

import java.util.List;

// Which part of a summary does a report belong to?
public final class SummarySections {

    private SummarySections() {
    }

    public record Section(String key, String title) {
    }

    public static final List<Section> ORDER = List.of(
        new Section("alerts", "Alerts"),
        new Section("traffic", "Traffic and roads"),
        new Section("publicIssues", "Public issues"),
        new Section("events", "Events"));

    public static String sectionOf(String category) {
        if (category == null) return "publicIssues";
        return switch (category) {
            case "Emergency", "Flood", "Theft", "Health" -> "alerts";
            case "Traffic", "Road Issue" -> "traffic";
            case "Event" -> "events";
            default -> "publicIssues";      // Water, Power Cut, General, and any category added later
        };
    }
}