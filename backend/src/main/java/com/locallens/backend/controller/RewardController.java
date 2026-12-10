package com.locallens.backend.controller;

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

import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.HotReportService;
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

    // top reporters, optionally for one city
    @GetMapping("/leaderboard")
    public ResponseEntity<Map<String, Object>> leaderboard(
        @RequestParam(required = false) String city,
        @RequestParam(defaultValue = "10") int limit,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(rewardService.leaderboard(city, limit, getEmailOrNull(authHeader)));
    }

    // reports that people are responding to right now
    @GetMapping("/hot")
    public ResponseEntity<List<Map<String, Object>>> hot(@RequestParam(required = false) String city) {
        return ResponseEntity.ok(hotReportService.hot(city));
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