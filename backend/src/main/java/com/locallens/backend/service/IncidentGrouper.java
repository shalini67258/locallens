package com.locallens.backend.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.locallens.backend.model.Post;

// Groups ALL reports into incidents in memory, the same way the feed groups them.
// The reward system uses this to know who reported an incident FIRST.
@Component
public class IncidentGrouper {

    private final SimilarityService similarityService;
    private final IncidentPolicy incidentPolicy;

    public IncidentGrouper(SimilarityService similarityService, IncidentPolicy incidentPolicy) {
        this.similarityService = similarityService;
        this.incidentPolicy = incidentPolicy;
    }

    // each incident is a list of reports, oldest first (so index 0 is the first reporter)
    public List<List<Post>> groupAll(List<Post> posts) {
        List<Post> newestFirst = new ArrayList<>(posts);
        newestFirst.sort((a, b) -> compare(b, a));

        Set<Long> processed = new HashSet<>();
        List<List<Post>> incidents = new ArrayList<>();

        for (Post seed : newestFirst) {
            if (processed.contains(seed.getId())) continue;

            String key = seed.getArea() == null ? "" : seed.getArea().split(",")[0].trim().toLowerCase();

            List<Post> candidates = new ArrayList<>();
            for (Post p : posts) {
                if (p.getId().equals(seed.getId())) {
                    candidates.add(p);
                    continue;
                }
                if (seed.getCategory() == null || !seed.getCategory().equals(p.getCategory())) continue;
                if (p.getArea() == null || !p.getArea().toLowerCase().contains(key)) continue;
                if (seed.getCreatedAt() == null || p.getCreatedAt() == null) continue;

                long hoursApart = Math.abs(Duration.between(seed.getCreatedAt(), p.getCreatedAt()).toHours());
                if (hoursApart <= incidentPolicy.maxWindowHours()) candidates.add(p);
            }

            List<Post> members = new ArrayList<>();
            for (Post m : similarityService.findGroup(seed, candidates, incidentPolicy::withinWindow)) {
                if (m.getId().equals(seed.getId()) || !processed.contains(m.getId())) {
                    members.add(m);
                    processed.add(m.getId());
                }
            }

            members.sort(IncidentGrouper::compare);   // oldest first
            incidents.add(members);
        }
        return incidents;
    }

    // oldest first; reports without a date go first; ties broken by id
    private static int compare(Post a, Post b) {
        if (a.getCreatedAt() == null && b.getCreatedAt() == null) return a.getId().compareTo(b.getId());
        if (a.getCreatedAt() == null) return -1;
        if (b.getCreatedAt() == null) return 1;
        int c = a.getCreatedAt().compareTo(b.getCreatedAt());
        return c != 0 ? c : a.getId().compareTo(b.getId());
    }
}