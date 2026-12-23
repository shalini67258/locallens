package com.locallens.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// The credibility rules in one place, with no database and no framework, so every number can be explained and tested.
// A credibility score describes how neighbours responded to a member's contributions. It is never a verdict on character.
public final class CredibilityRules {

    private CredibilityRules() {
    }

    public static final int BASE_SCORE = 50;
    public static final int MIN_EVIDENCE = 3;            // decided reports or votes needed before any score is shown
    public static final int CONFIRMERS_NEEDED = 3;       // different accounts that must confirm a report for it to count in full
    public static final int MAX_CREDITS_PER_CONFIRMER = 2;   // one neighbour can help your score at most twice

    // everything the score is built from
    public record Evidence(int trustedCredited, int trustedDiscounted, int rejected, int removed, int aiSuspicious,
                           int correctVotes, int wrongVotes, int comments, int accountAgeDays) {
    }

    public record Part(String key, String label, int points, String explanation) {
    }

    public record Result(Integer score, String label, String tone, String summary,
                         int evidenceUnits, int neededUnits, int base, List<Part> parts) {
    }

    public record Credit(int credited, int discounted) {
    }

    public static Result evaluate(Evidence e) {
        List<Part> parts = new ArrayList<>();

        int trusted = Math.min(30, 6 * e.trustedCredited());
        parts.add(new Part("trusted", "Reports confirmed by neighbours", trusted,
            e.trustedCredited() + " report(s) confirmed by at least 3 different established accounts: +6 each, up to +30."));

        int discounted = Math.min(6, 2 * e.trustedDiscounted());
        parts.add(new Part("discounted", "Confirmed, but only partly counted", discounted,
            e.trustedDiscounted() + " confirmed report(s) counted less, because the confirmations came mostly from brand-new accounts or from the same few people: +2 each, up to +6."));

        int correct = Math.min(10, e.correctVotes());
        parts.add(new Part("correctVotes", "Votes the community agreed with", correct,
            e.correctVotes() + " vote(s) on reports that neighbours later decided the same way: +1 each, up to +10."));

        int wrong = -Math.min(5, e.wrongVotes() / 2);
        parts.add(new Part("wrongVotes", "Votes the community disagreed with", wrong,
            e.wrongVotes() + " vote(s) that neighbours later decided the other way. Every 2 cost 1 point, up to -5, so a single disagreement costs nothing."));

        int comments = Math.min(5, e.comments() / 2);
        parts.add(new Part("comments", "Comments", comments,
            e.comments() + " comment(s): +1 for every 2, up to +5."));

        int age = Math.min(5, e.accountAgeDays() / 30);
        parts.add(new Part("age", "Time on LocalLens", age,
            e.accountAgeDays() + " day(s) since joining: +1 per 30 days, up to +5."));

        int rejected = -Math.min(40, 8 * e.rejected());
        parts.add(new Part("rejected", "Reports the community did not support", rejected,
            e.rejected() + " report(s) that at least 3 neighbours denied, with more denials than confirmations: -8 each, up to -40."));

        int removed = -Math.min(45, 15 * e.removed());
        parts.add(new Part("removed", "Reports removed by moderators", removed,
            e.removed() + " report(s) removed by a moderator after review: -15 each, up to -45."));

        int suspicious = -Math.min(10, 2 * e.aiSuspicious());
        parts.add(new Part("suspicious", "Reports the AI flagged as suspicious", suspicious,
            e.aiSuspicious() + " report(s) that the AI found suspicious: -2 each, up to -10. The AI is only a signal, never a verdict."));

        int raw = BASE_SCORE;
        for (Part p : parts) raw += p.points();
        int score = Math.max(0, Math.min(100, raw));

        int positives = e.trustedCredited() + e.trustedDiscounted();
        int negatives = e.rejected() + e.removed();
        int units = positives + negatives + (e.correctVotes() + e.wrongVotes()) / 3;
        boolean rated = units >= MIN_EVIDENCE;

        String label;
        String tone;
        String summary;

        if (!rated) {
            label = "Not rated yet";
            tone = "grey";
            summary = "A credibility score appears after " + MIN_EVIDENCE + " decided reports or votes (so far: " + units
                + "). Everyone starts here, and it is not a bad sign.";
        } else if (score >= 85 && e.trustedCredited() >= 3 && negatives == 0) {
            label = "Highly reliable";
            tone = "green";
            summary = "Several of this member's reports were confirmed by different neighbours, and none were rejected or removed.";
        } else if (score >= 70) {
            label = "Reliable";
            tone = "green";
            summary = "Most of this member's reports were confirmed by neighbours.";
        } else if (score >= 50) {
            label = "Building a record";
            tone = "cyan";
            summary = "This member has some confirmed activity and is still building a track record.";
        } else if (negatives >= 2 && negatives > positives && score < 40) {
            label = "Needs caution";
            tone = "orange";
            summary = "Several of this member's reports were not supported by neighbours or were removed by moderators. "
                + "This does not prove dishonesty: check the evidence on each report.";
        } else {
            label = "Mixed record";
            tone = "yellow";
            summary = "This member's reports have received mixed responses from neighbours.";
        }

        return new Result(rated ? score : null, label, tone, summary, units, MIN_EVIDENCE, BASE_SCORE, parts);
    }

    // Anti-gaming: how many of a member's confirmed reports count IN FULL?
    // A report counts in full only if at least 3 different accounts that qualify (old enough) confirmed it,
    // and each neighbour can help the same member's score at most twice. Everything else is "discounted".
    // The list must be in date order (oldest report first).
    public static Credit credit(List<List<String>> confirmersByTrustedReport, Predicate<String> qualifies) {
        Map<String, Integer> used = new HashMap<>();
        int credited = 0;
        int discounted = 0;

        for (List<String> confirmers : confirmersByTrustedReport) {
            Set<String> usable = new LinkedHashSet<>();
            for (String c : confirmers) {
                if (c == null || !qualifies.test(c)) continue;
                if (used.getOrDefault(c, 0) >= MAX_CREDITS_PER_CONFIRMER) continue;
                usable.add(c);
            }
            if (usable.size() >= CONFIRMERS_NEEDED) {
                credited++;
                for (String c : usable) used.merge(c, 1, Integer::sum);
            } else {
                discounted++;
            }
        }
        return new Credit(credited, discounted);
    }

    // the plain-language rules shown on every profile
    public static List<String> rules() {
        return List.of(
            "Everyone starts neutral. A score is shown only after " + MIN_EVIDENCE + " decided reports or votes, so nobody is judged on a single event.",
            "A report counts as confirmed when at least 3 different neighbours confirm it and more people confirm it than deny it.",
            "A report counts as not supported only when at least 3 neighbours deny it and more deny it than confirm it. One person disagreeing changes nothing.",
            "Only the first report of an incident counts. Reporting the same incident again earns and costs nothing.",
            "Confirmations from accounts younger than a day are not counted in full, and each neighbour can help the same member's score at most twice.",
            "Nobody can confirm, deny or comment on a report they posted themselves.",
            "A vote earns credit only when the community later decides the same way, and disagreeing is never penalised on its own.",
            "Reports removed by a moderator after review count against the score. AI suspicion is a small signal and never decides anything alone.",
            "The score is recalculated from live data every few seconds, so it follows new activity.",
            "A low score is not a verdict on a person. It shows how neighbours responded, and every report still shows its own evidence."
        );
    }
}