package com.locallens.backend.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.locallens.backend.model.Post;

// Measures how well the merging works, using reports that a person has grouped by hand.
//
// CSV columns:  id,area,category,persistence,createdAt,incident,text
// Reports with the same "incident" value are the SAME incident in the human grouping.
// Every PAIR of reports is then checked: did the system put them together, and should it have?
public final class MergeEvaluator {

    private MergeEvaluator() {
    }

    public record Data(List<Post> posts, Map<Long, String> incidentOf) {
    }

    // ---------------- load the labelled reports ----------------
    public static Data load(InputStream in) throws IOException {
        List<Post> posts = new ArrayList<>();
        Map<Long, String> incidentOf = new HashMap<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line = reader.readLine();   // header
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;

                String[] f = line.split(",", 7);   // the text is last, so it may be anything
                if (f.length < 7) continue;

                Post p = new Post();
                p.setId(Long.parseLong(f[0].trim()));
                p.setArea(f[1].trim());
                p.setCategory(f[2].trim());
                p.setPersistence(f[3].trim().isEmpty() ? null : f[3].trim());
                p.setCreatedAt(LocalDateTime.parse(f[4].trim()));
                p.setContent(f[6].trim());

                posts.add(p);
                incidentOf.put(p.getId(), f[5].trim());
            }
        }
        return new Data(posts, incidentOf);
    }

    // ---------------- group the reports exactly like PostService.mergeSimilarPosts does ----------------
    private static Map<Long, Integer> cluster(Data data, SimilarityService sim, IncidentPolicy policy) {
        List<Post> newestFirst = new ArrayList<>(data.posts());
        newestFirst.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));

        Map<Long, Integer> clusterOf = new HashMap<>();
        Set<Long> processed = new HashSet<>();
        int next = 0;

        for (Post seed : newestFirst) {
            if (processed.contains(seed.getId())) continue;

            // candidates as the database query returns them: same category and area, within the widest window
            String key = seed.getArea().split(",")[0].trim().toLowerCase();
            List<Post> candidates = new ArrayList<>();
            for (Post p : data.posts()) {
                if (!p.getCategory().equals(seed.getCategory())) continue;
                if (!p.getArea().toLowerCase().contains(key)) continue;
                long hoursApart = Math.abs(Duration.between(seed.getCreatedAt(), p.getCreatedAt()).toHours());
                if (hoursApart <= policy.maxWindowHours()) candidates.add(p);
            }

            int id = next++;
            for (Post member : sim.findGroup(seed, candidates, policy::withinWindow)) {
                if (member.getId().equals(seed.getId()) || !processed.contains(member.getId())) {
                    clusterOf.put(member.getId(), id);
                    processed.add(member.getId());
                }
            }
        }
        return clusterOf;
    }

    // ---------------- score it: precision, recall, F1 over all pairs ----------------
    public static Map<String, Object> evaluate(Data data, SimilarityService sim, IncidentPolicy policy) {
        Map<Long, Integer> clusterOf = cluster(data, sim, policy);
        List<Post> posts = data.posts();

        int tp = 0, fp = 0, fn = 0, tn = 0;
        List<String> falseMerges = new ArrayList<>();
        List<String> missedMerges = new ArrayList<>();

        for (int i = 0; i < posts.size(); i++) {
            for (int j = i + 1; j < posts.size(); j++) {
                Post a = posts.get(i);
                Post b = posts.get(j);

                boolean shouldMerge = data.incidentOf().get(a.getId()).equals(data.incidentOf().get(b.getId()));
                boolean didMerge = clusterOf.get(a.getId()).equals(clusterOf.get(b.getId()));

                if (shouldMerge && didMerge) tp++;
                else if (!shouldMerge && didMerge) { fp++; falseMerges.add(pair(a, b)); }
                else if (shouldMerge) { fn++; missedMerges.add(pair(a, b)); }
                else tn++;
            }
        }

        double precision = tp + fp == 0 ? 0 : (double) tp / (tp + fp);
        double recall = tp + fn == 0 ? 0 : (double) tp / (tp + fn);
        double f1 = precision + recall == 0 ? 0 : 2 * precision * recall / (precision + recall);
        int total = tp + fp + fn + tn;

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("threshold", sim.getThreshold());
        r.put("reports", posts.size());
        r.put("pairs", total);
        r.put("truePositives", tp);
        r.put("falsePositives", fp);
        r.put("falseNegatives", fn);
        r.put("trueNegatives", tn);
        r.put("precision", round(precision));
        r.put("recall", round(recall));
        r.put("f1", round(f1));
        r.put("accuracy", round(total == 0 ? 0 : (double) (tp + tn) / total));
        r.put("falseMerges", falseMerges.size() > 30 ? falseMerges.subList(0, 30) : falseMerges);
        r.put("missedMerges", missedMerges.size() > 30 ? missedMerges.subList(0, 30) : missedMerges);
        return r;
    }

    // ---------------- the same score at several thresholds (to show how 0.35 was chosen) ----------------
    public static List<Map<String, Object>> sweep(Data data, IncidentPolicy policy, double... thresholds) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (double t : thresholds) {
            Map<String, Object> full = evaluate(data, new SimilarityService().withThreshold(t), policy);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("threshold", t);
            row.put("precision", full.get("precision"));
            row.put("recall", full.get("recall"));
            row.put("f1", full.get("f1"));
            row.put("falsePositives", full.get("falsePositives"));
            row.put("falseNegatives", full.get("falseNegatives"));
            rows.add(row);
        }
        return rows;
    }

    private static String pair(Post a, Post b) {
        return "#" + a.getId() + " \"" + a.getContent() + "\"  and  #" + b.getId() + " \"" + b.getContent() + "\"";
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}