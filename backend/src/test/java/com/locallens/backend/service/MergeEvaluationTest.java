package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.locallens.backend.model.Post;

class MergeEvaluationTest {

    private final IncidentPolicy policy = new IncidentPolicy();

    private MergeEvaluator.Data load() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/evaluation/merge-reports.csv")) {
            return MergeEvaluator.load(in);
        }
    }

    @Test
    void mergingMeetsTheTargetsOnTheLabelledReports() throws Exception {
        Map<String, Object> r = MergeEvaluator.evaluate(load(), new SimilarityService(), policy);

        double precision = (double) r.get("precision");
        double recall = (double) r.get("recall");
        System.out.println("merging: precision=" + precision + " recall=" + recall + " f1=" + r.get("f1"));

        assertTrue(precision >= 0.85, "precision should be at least 0.85 but was " + precision);
        assertTrue(recall >= 0.65, "recall should be at least 0.65 but was " + recall);
    }

    @Test
    void fiveReportsOfOnePowerCutBecomeOneIncident() throws Exception {
        MergeEvaluator.Data data = load();
        SimilarityService sim = new SimilarityService();

        List<Post> candidates = data.posts().stream()
            .filter(p -> p.getCategory().equals("Power Cut")
                && p.getArea().equals("Kukatpally")
                && p.getCreatedAt().getMonthValue() == 9)
            .toList();
        Post seed = candidates.stream().filter(p -> p.getId() == 2L).findFirst().get();

        Set<Long> group = new HashSet<>();
        for (Post p : sim.findGroup(seed, candidates, policy::withinWindow)) group.add(p.getId());

        assertTrue(group.containsAll(List.of(1L, 2L, 3L, 4L, 5L)),
            "reports 1 to 5 should be one incident but the group was " + group);
    }
}