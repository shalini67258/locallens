package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AiEvaluatorTest {

    private final List<AiEvaluator.Sample> samples = List.of(
        new AiEvaluator.Sample("Emergency", "genuine", "High", "Short", "real one"),
        new AiEvaluator.Sample("Emergency", "genuine", "High", "Short", "real two"),
        new AiEvaluator.Sample("General", "fake", "", "", "fake one"),
        new AiEvaluator.Sample("General", "fake", "", "", "fake two"));

    // real one: all correct | real two: wrongly called fake, severity one level off, duration one level off
    // fake one: caught      | fake two: missed (called genuine)
    private final List<AiEvaluator.Prediction> predictions = List.of(
        new AiEvaluator.Prediction("Likely Real", "High", "Short"),
        new AiEvaluator.Prediction("Suspicious", "Medium", "Ongoing"),
        new AiEvaluator.Prediction("Suspicious", null, null),
        new AiEvaluator.Prediction("Likely Real", null, null));

    @SuppressWarnings("unchecked")
    private Map<String, Object> part(String name) {
        return (Map<String, Object>) AiEvaluator.score(samples, predictions).get(name);
    }

    @Test
    void credibilityCountsAreCorrect() {
        Map<String, Object> c = part("credibility");
        assertEquals(1, c.get("fakeCaught"));
        assertEquals(1, c.get("fakeMissed"));
        assertEquals(1, c.get("falseAlarms"));
        assertEquals(1, c.get("genuineKept"));
    }

    @Test
    void credibilityRatesAreCorrect() {
        Map<String, Object> c = part("credibility");
        assertEquals(0.5, (double) c.get("accuracy"));
        assertEquals(0.5, (double) c.get("fakePrecision"));
        assertEquals(0.5, (double) c.get("fakeRecall"));
    }

    @Test
    void severityIsExactHalfTheTimeAndAlwaysWithinOneLevel() {
        Map<String, Object> s = part("severity");
        assertEquals(0.5, (double) s.get("exactAccuracy"));
        assertEquals(1.0, (double) s.get("withinOneLevel"));
    }
}