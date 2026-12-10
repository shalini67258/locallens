package com.locallens.backend.controller;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.model.Post;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.PostService;

@RestController
@RequestMapping("/api/posts")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class SimilarReportController {

    @Autowired
    private PostService postService;

    @Autowired
    private JwtUtil jwtUtil;

    // Called by the Post page while you type: does this incident already have a report?
    @GetMapping("/similar")
    public ResponseEntity<Map<String, Object>> similar(
        @RequestParam String area,
        @RequestParam String category,
        @RequestParam String content,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> matches = new ArrayList<>();
        response.put("matches", matches);

        String text = content.trim();
        if (area.isBlank() || category.isBlank() || text.length() < 10) {
            return ResponseEntity.ok(response);
        }

        // a draft that is never saved: it is only used to look for similar reports
        Post draft = new Post();
        draft.setId(-1L);
        draft.setArea(area.trim());
        draft.setCategory(category.trim());
        draft.setContent(text);
        draft.setCreatedAt(LocalDateTime.now());

        List<Post> existing = new ArrayList<>();
        for (Post p : postService.findGroup(draft)) {
            if (p.getId() != null && p.getId() > 0) existing.add(p);
        }
        if (existing.isEmpty()) return ResponseEntity.ok(response);

        existing.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));   // newest first
        String email = getEmailOrNull(authHeader);

        for (Map<String, Object> card : postService.mergeSimilarPosts(existing)) {
            boolean mine = false;
            if (email != null && card.get("reportedBy") instanceof List<?> reporters) {
                mine = reporters.contains(email);
            }

            Map<String, Object> safe = new HashMap<>(card);
            safe.remove("reportedBy");        // never send other people's emails
            safe.put("mine", mine);
            matches.add(safe);

            if (matches.size() >= 3) break;
        }
        return ResponseEntity.ok(response);
    }

    private String getEmailOrNull(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            return jwtUtil.extractEmail(authHeader.substring(7));
        } catch (Exception e) {
            return null;
        }
    }
}