package com.locallens.backend.service;

// The voting rules in one place (no database), so every case can be tested.
//  - one confirm-or-deny vote per member per report, and one upvote per member per report
//  - a member may change or take back their vote until the community has decided the report
//  - after the decision (3 or more confirmations, or 3 or more denials) existing votes are locked
public final class VoteRules {

    private VoteRules() {
    }

    public enum Result { ADD, SWITCH, RETRACT, LOCKED }

    // requested = "confirm" or "deny"; existing = the member's current confirm/deny vote, or null; decided = see decided()
    public static Result decide(String requested, String existing, boolean decided) {
        if (existing == null) return Result.ADD;
        if (decided) return Result.LOCKED;
        return existing.equals(requested) ? Result.RETRACT : Result.SWITCH;
    }

    // has the community already trusted or rejected this report?
    public static boolean decided(int confirmed, int denied) {
        return ReputationRules.isTrusted(confirmed, denied) || ReputationRules.isRejected(confirmed, denied);
    }
}