package com.locallens.backend.service;

import java.util.Set;

// Who may edit a report, and what a report must look like. No database, so it can be tested.
public final class PostRules {

    private PostRules() {
    }

    public static final Set<String> CATEGORIES = Set.of(
        "Emergency", "Traffic", "Water", "Event", "Power Cut", "Road Issue", "Flood", "Theft", "Health", "General");

    // only the real author; anonymous posts belong to nobody, so nobody can edit them
    public static boolean isOwner(String owner, String requester) {
        if (owner == null || requester == null) return false;
        String o = owner.trim().toLowerCase();
        String r = requester.trim().toLowerCase();
        return !o.isEmpty() && !o.startsWith("anonymous") && o.equals(r);
    }

    // once neighbours have voted or commented, the text may not change under them
    public static String editBlockReason(int confirmed, int denied, int upvotes, int comments) {
        if (confirmed + denied + upvotes > 0 || comments > 0) {
            return "Neighbours have already responded to this report, so it can no longer be edited. "
                + "You can delete it and post a corrected report.";
        }
        return null;
    }

    // returns a message when something is wrong, or null when the report is fine
    public static String validate(String content, String category, String area) {
        String text = content == null ? "" : content.trim();
        if (text.length() < 10) return "Describe what is happening in at least 10 characters.";
        if (text.length() > 500) return "The description is too long (maximum 500 characters).";
        if (category == null || !CATEGORIES.contains(category.trim())) return "Choose a valid category.";
        String place = area == null ? "" : area.trim();
        if (place.isEmpty()) return "Choose the location of the incident.";
        if (place.length() > 255) return "The location text is too long (maximum 255 characters).";
        return null;
    }
}