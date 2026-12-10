package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;

@Service
public class HotReportService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostService postService;

    private static final int HOURS = 24;
    private static final int MIN_HEAT = 5;       // a lone report with no response is never "hot"
    private static final int MAX_RESULTS = 3;

    // heat = reports x3 + confirmations x2 + upvotes + supporting comments - denials x2
    public List<Map<String, Object>> hot(String city) {
        LocalDateTime since = LocalDateTime.now().minusHours(HOURS);
        String key = city == null ? "" : city.trim().toLowerCase();

        List<Post> recent = postRepository.findAllByOrderByCreatedAtDesc().stream()
            .filter(p -> p.getCreatedAt() != null && p.getCreatedAt().isAfter(since))
            .filter(p -> key.isEmpty() || (p.getArea() != null && p.getArea().toLowerCase().contains(key)))
            .limit(100)
            .toList();

        List<Map<String, Object>> hot = new ArrayList<>();

        for (Map<String, Object> c : postService.mergeSimilarPosts(recent)) {
            if ("Likely False".equals(c.get("verdict"))) continue;

            int heat = num(c.get("reportCount")) * 3
                + num(c.get("confirmedCount")) * 2
                + num(c.get("upvotes"))
                + num(c.get("commentSupports"))
                - num(c.get("deniedCount")) * 2;
            if (heat < MIN_HEAT) continue;

            String[] parts = String.valueOf(c.get("area")).split(",");

            Map<String, Object> item = new HashMap<>();
            item.put("id", c.get("id"));
            item.put("emoji", c.get("emoji"));
            item.put("category", c.get("category"));
            item.put("area", parts[0].trim());
            item.put("content", c.get("content"));
            item.put("verdict", c.get("verdict"));
            item.put("trustScore", c.get("trustScore"));
            item.put("severity", c.get("severity"));
            item.put("reportCount", c.get("reportCount"));
            item.put("confirmedCount", c.get("confirmedCount"));
            item.put("createdAt", c.get("createdAt"));
            item.put("heat", heat);
            hot.add(item);
        }

        hot.sort((a, b) -> Integer.compare(num(b.get("heat")), num(a.get("heat"))));
        return hot.size() > MAX_RESULTS ? new ArrayList<>(hot.subList(0, MAX_RESULTS)) : hot;
    }

    private int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}