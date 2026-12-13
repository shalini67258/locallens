package com.locallens.backend.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.model.User;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.HotReportService;
import com.locallens.backend.service.MemberId;
import com.locallens.backend.service.RewardService;

@RestController
@RequestMapping("/api/rewards")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class RewardController {

    @Autowired
    private RewardService rewardService;

    @Autowired
    private HotReportService hotReportService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    // my points, badge, rank and progress
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            Map<String, Object> error = new HashMap<>();
            error.put("error", "Please login");
            return ResponseEntity.status(401).body(error);
        }
        return ResponseEntity.ok(rewardService.myStats(email));
    }

    // top reporters, optionally for one city. Other members appear as "First L." only.
    @GetMapping("/leaderboard")
    public ResponseEntity<Map<String, Object>> leaderboard(
        @RequestParam(required = false) String city,
        @RequestParam(defaultValue = "10") int limit,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> result = rewardService.leaderboard(city, limit, getEmailOrNull(authHeader));

        if (result.get("entries") instanceof List<?> entries) {
            for (Object o : entries) {
                if (o instanceof Map<?, ?> raw) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> entry = (Map<String, Object>) raw;
                    if (!Boolean.TRUE.equals(entry.get("you"))) {
                        entry.put("name", shortName(String.valueOf(entry.get("name"))));
                    }
                }
            }
        }
        return ResponseEntity.ok(result);
    }

    // reports that people are responding to right now
    @GetMapping("/hot")
    public ResponseEntity<List<Map<String, Object>>> hot(@RequestParam(required = false) String city) {
        return ResponseEntity.ok(hotReportService.hot(city));
    }

    // A member's PUBLIC profile (opened by clicking a reporter's name). No email, no city, no private details.
    @GetMapping("/member/{memberId}")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Map<String, Object>> member(@PathVariable String memberId) {
        for (User u : userRepository.findAll()) {
            if (u.getEmail() == null || !MemberId.of(u.getEmail()).equals(memberId)) continue;

            Map<String, Object> stats = rewardService.myStats(u.getEmail());
            Map<String, Object> summary = (Map<String, Object>) stats.get("summary");
            List<Map<String, Object>> achievements = (List<Map<String, Object>>) stats.get("achievements");

            List<Map<String, Object>> earned = new ArrayList<>();
            for (Map<String, Object> a : achievements) {
                if (Boolean.TRUE.equals(a.get("earned"))) {
                    Map<String, Object> m = new HashMap<>();
                    m.put("emoji", a.get("emoji"));
                    m.put("name", a.get("name"));
                    m.put("description", a.get("description"));
                    earned.add(m);
                }
            }

            int trusted = num(summary.get("trustedReports"));
            int rejected = num(summary.get("rejectedReports"));

            Map<String, Object> profile = new HashMap<>();
            profile.put("name", shortName(u.getName()));
            profile.put("level", stats.get("badge"));
            profile.put("rank", stats.get("rank"));
            profile.put("totalMembers", stats.get("totalUsers"));
            profile.put("reports", stats.get("totalPosts"));
            profile.put("trustedReports", trusted);
            profile.put("waitingReports", summary.get("waitingReports"));
            profile.put("correctVotes", summary.get("correctVotes"));
            profile.put("comments", summary.get("commentsMade"));
            profile.put("accuracy", trusted + rejected == 0 ? null : Math.round(100.0 * trusted / (trusted + rejected)));
            profile.put("achievements", earned);
            profile.put("totalAchievements", stats.get("totalAchievements"));
            return ResponseEntity.ok(profile);
        }

        Map<String, Object> error = new HashMap<>();
        error.put("error", "This member's profile is not available");
        return ResponseEntity.status(404).body(error);
    }

    private int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    // "Shalini Aligeti" -> "Shalini A."
    private String shortName(String name) {
        if (name == null || name.isBlank() || name.equals("null")) return "Member";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0];
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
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