package com.locallens.backend.service;

import java.util.List;

// The moderation rules in one place. Change a number here to change the behaviour.
public final class ModerationPolicy {

    private ModerationPolicy() {
    }

    public static final int REVIEW_THRESHOLD = 3;          // different people who must flag a card
    public static final int MAX_FLAGS_PER_USER_PER_DAY = 10;
    public static final int MAX_NOTE_LENGTH = 200;

    public static final List<String> REASONS = List.of(
        "Spam", "Fake or misleading", "Offensive", "Wrong location", "Other"
    );
}