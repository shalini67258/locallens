package com.locallens.backend.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;

@Service
public class SimilarityService {

    // Two reports are "the same incident" if cosine similarity >= THRESHOLD AND they share at least MIN_SHARED_WORDS.
    // 0.35 keeps precision high: wrongly merging two different incidents is worse than leaving two apart.
    public static final double THRESHOLD = 0.35;
    public static final int MIN_SHARED_WORDS = 2;

    // only the evaluation tools change this, to compare thresholds
    private double threshold = THRESHOLD;

    public SimilarityService withThreshold(double value) {
        this.threshold = value;
        return this;
    }

    public double getThreshold() {
        return threshold;
    }

    // Filler words that say nothing about WHAT happened
    private static final Set<String> STOP_WORDS = new HashSet<>(List.of(
        "the", "and", "for", "are", "was", "were", "has", "have", "had", "been", "with",
        "from", "that", "this", "there", "here", "its", "our", "your", "their", "please",
        "kindly", "since", "near", "around", "about", "into", "very", "also", "just",
        "still", "again", "today", "now", "all", "any", "some", "can", "will", "would",
        "should", "could", "not", "but", "you", "they", "them", "who", "what", "when",
        "where", "which", "while", "due", "area", "colony"
    ));

    // Different words that mean the same thing are turned into ONE word
    private static final Map<String, String> SYNONYMS = new HashMap<>();

    static {
        group("power", "current", "electricity", "electric", "electrical", "powercut");
        group("outage", "cut", "outage", "shutdown", "failure", "failed", "disrupted",
              "disruption", "interrupted", "interruption", "blackout", "off", "gone");
        group("accident", "accident", "crash", "collision", "collided");
        group("flood", "flood", "flooded", "flooding", "waterlogging", "waterlogged", "inundated");
        group("traffic", "traffic", "jam", "jammed", "congestion", "congested");
        group("block", "block", "blocked", "blocking", "blockage");
        group("pothole", "pothole", "potholes", "crater");
        group("garbage", "garbage", "trash", "waste", "rubbish", "litter");
        group("fire", "fire", "blaze", "burning");
        group("water", "water", "tap", "taps");
        group("shortage", "shortage", "scarcity");
    }

    private static void group(String canonical, String... words) {
        for (String w : words) SYNONYMS.put(w, canonical);
    }

    // text -> list of meaningful words
    public List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;

        String cleaned = text.toLowerCase().replaceAll("[^a-z0-9]+", " ").trim();
        if (cleaned.isEmpty()) return out;

        for (String token : cleaned.split("\\s+")) {
            if (token.length() < 3) continue;
            if (STOP_WORDS.contains(token)) continue;

            String word = SYNONYMS.get(token);
            if (word == null) {
                String stem = stem(token);
                word = SYNONYMS.getOrDefault(stem, stem);
            }
            out.add(word);
        }
        return out;
    }

    // light stemming: "working" -> "work", "lights" -> "light"
    private String stem(String w) {
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    // Which reports belong to the SAME incident as the seed?
    // Reports are LINKED when `allowed` says they may be grouped (same time window) and they say the same
    // thing or are similar enough. An incident is every report connected through those links.
    public List<Post> findGroup(Post seed, List<Post> candidates, BiPredicate<Post, Post> allowed) {
        List<Post> docs = new ArrayList<>(candidates);

        boolean seedIncluded = false;
        for (Post p : docs) {
            if (p.getId().equals(seed.getId())) {
                seedIncluded = true;
                break;
            }
        }
        if (!seedIncluded) docs.add(seed);
        int n = docs.size();

        // tokens for every report + in how many reports does each word appear?
        List<List<String>> tokens = new ArrayList<>();
        Map<String, Integer> df = new HashMap<>();
        for (Post p : docs) {
            List<String> t = tokenize(p.getContent());
            tokens.add(t);
            for (String term : new HashSet<>(t)) df.merge(term, 1, Integer::sum);
        }

        // IDF: rare words weigh more, words found in every report weigh less
        Map<String, Double> idf = new HashMap<>();
        for (Map.Entry<String, Integer> e : df.entrySet()) {
            idf.put(e.getKey(), Math.log((n + 1.0) / (e.getValue() + 1.0)) + 1.0);
        }

        List<Map<String, Double>> vectors = new ArrayList<>();
        for (List<String> t : tokens) vectors.add(vector(t, idf));

        // link similar reports (union-find)
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                Post a = docs.get(i);
                Post b = docs.get(j);
                if (!allowed.test(a, b)) continue;

                boolean sameText = a.getContent().equalsIgnoreCase(b.getContent());
                boolean similar = sharedWords(vectors.get(i), vectors.get(j)) >= MIN_SHARED_WORDS
                    && cosine(vectors.get(i), vectors.get(j)) >= threshold;

                if (sameText || similar) {
                    int ra = root(parent, i);
                    int rb = root(parent, j);
                    if (ra != rb) parent[ra] = rb;
                }
            }
        }

        int seedIndex = 0;
        for (int i = 0; i < n; i++) {
            if (docs.get(i).getId().equals(seed.getId())) seedIndex = i;
        }
        int seedRoot = root(parent, seedIndex);

        List<Post> group = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (root(parent, i) == seedRoot) group.add(docs.get(i));
        }
        return group;
    }

    private int root(int[] parent, int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]];
            x = parent[x];
        }
        return x;
    }

    // Older, simpler version: only reports similar to the seed itself (no chaining). Kept for tests.
    public List<Post> findSimilar(Post seed, List<Post> candidates) {
        return findGroup(seed, candidates, (a, b) -> a.getId().equals(seed.getId()) || b.getId().equals(seed.getId()))
            .stream()
            .toList();
    }

    // TF-IDF vector: word -> (how many times it appears) x (how rare it is)
    private Map<String, Double> vector(List<String> tokens, Map<String, Double> idf) {
        Map<String, Double> v = new HashMap<>();
        for (String t : tokens) v.merge(t, 1.0, Double::sum);
        v.replaceAll((term, tf) -> tf * idf.getOrDefault(term, 1.0));
        return v;
    }

    // cosine similarity = dot(a, b) / (|a| x |b|)   ->   0 = nothing in common, 1 = identical
    private double cosine(Map<String, Double> a, Map<String, Double> b) {
        double dot = 0;
        for (Map.Entry<String, Double> e : a.entrySet()) {
            Double other = b.get(e.getKey());
            if (other != null) dot += e.getValue() * other;
        }
        double na = norm(a);
        double nb = norm(b);
        return (na == 0 || nb == 0) ? 0 : dot / (na * nb);
    }

    private double norm(Map<String, Double> v) {
        double sum = 0;
        for (double x : v.values()) sum += x * x;
        return Math.sqrt(sum);
    }

    private int sharedWords(Map<String, Double> a, Map<String, Double> b) {
        int shared = 0;
        for (String key : a.keySet()) if (b.containsKey(key)) shared++;
        return shared;
    }
}