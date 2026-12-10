package com.locallens.backend.controller;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.EvaluationService;
import com.locallens.backend.service.ModerationService;

@RestController
@RequestMapping("/api/evaluation")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class EvaluationController {

    @Autowired
    private EvaluationService evaluationService;

    @Autowired
    private ModerationService moderationService;

    @Autowired
    private JwtUtil jwtUtil;

    @GetMapping("/merging")
    public ResponseEntity<?> merging(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;
        try {
            return ResponseEntity.ok(evaluationService.merging());
        } catch (IOException e) {
            return error(500, "Could not read the evaluation data");
        }
    }

    @PostMapping("/ai/start")
    public ResponseEntity<?> startAi(
        @RequestParam(defaultValue = "20") int limit,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;
        try {
            return ResponseEntity.ok(evaluationService.startAi(limit));
        } catch (IOException e) {
            return error(500, "Could not read the evaluation data");
        }
    }

    @GetMapping("/ai/status")
    public ResponseEntity<?> aiStatus(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;
        return ResponseEntity.ok(evaluationService.aiStatus());
    }

    // null means "this person is an admin, carry on"
    private ResponseEntity<Map<String, Object>> requireAdmin(String authHeader) {
        String email = getEmailOrNull(authHeader);
        if (email == null) return error(401, "Please login");
        if (!moderationService.isAdmin(email)) return error(403, "Admins only");
        return null;
    }

    private ResponseEntity<Map<String, Object>> error(int status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("error", message);
        return ResponseEntity.status(status).body(body);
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