package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.locallens.backend.model.Post;

class IncidentGrouperTest {

    private final IncidentGrouper grouper = new IncidentGrouper(new SimilarityService(), new IncidentPolicy());

    private Post post(long id, String category, String text, LocalDateTime at) {
        Post p = new Post();
        p.setId(id);
        p.setArea("Kukatpally");
        p.setCategory(category);
        p.setContent(text);
        p.setCreatedAt(at);
        return p;
    }

    @Test
    void sameIncidentGroupsTogetherWithTheEarliestReportFirst() {
        LocalDateTime day = LocalDateTime.of(2026, 9, 5, 8, 0);
        // the later report is listed first on purpose: the grouper must still put the earliest report first
        List<Post> posts = List.of(
            post(2, "Power Cut", "No current since morning", day.plusMinutes(30)),
            post(1, "Power Cut", "Power cut since morning", day));

        List<List<Post>> incidents = grouper.groupAll(posts);

        assertEquals(1, incidents.size());
        assertEquals(1L, incidents.get(0).get(0).getId());
        assertEquals(2L, incidents.get(0).get(1).getId());
    }

    @Test
    void theSameWordsThirtyDaysLaterAreADifferentIncident() {
        LocalDateTime day = LocalDateTime.of(2026, 9, 5, 8, 0);
        List<Post> posts = new ArrayList<>();
        posts.add(post(1, "Power Cut", "Power cut since morning", day));
        posts.add(post(2, "Power Cut", "Power cut since morning", day.plusDays(30)));

        assertEquals(2, grouper.groupAll(posts).size());
    }
}