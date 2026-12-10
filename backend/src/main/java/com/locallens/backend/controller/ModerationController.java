package com.locallens.backend.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.ModerationService;

@RestController
@RequestMapping("/api/moderation")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class ModerationController {

    @Autowired
    private ModerationService moderationService;

    @Autowired
    private JwtUtil jwtUtil;

    // ---------------- MEMBERS ----------------

    @PostMapping("/flag")
    public ResponseEntity<Map<String, Object>> flag(
        @RequestBody Map<String, Object> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        if (email == null) return error(401, "Please login to flag a report");

        if (!(body.get("postId") instanceof Number postId)) return error(400, "postId is required");

        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));
        String note = body.get("note") == null ? "" : String.valueOf(body.get("note"));

        return ResponseEntity.ok(moderationService.flag(email, postId.longValue(), reason, note));
    }

    // ---------------- ADMINS ONLY ----------------

    @GetMapping("/queue")
    public ResponseEntity<?> queue(
        @RequestParam(defaultValue = "flagged") String type,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;
        return ResponseEntity.ok(moderationService.queue(type));
    }

    @PostMapping("/posts/{id}/remove")
    public ResponseEntity<?> remove(
        @PathVariable Long id,
        @RequestBody(required = false) Map<String, String> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;

        String note = body == null ? null : body.get("note");
        moderationService.remove(getEmailOrNull(authHeader), id, note);

        Map<String, Object> ok = new HashMap<>();
        ok.put("message", "Report removed");
        return ResponseEntity.ok(ok);
    }

    @PostMapping("/posts/{id}/dismiss")
    public ResponseEntity<?> dismiss(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;

        int cleared = moderationService.dismiss(getEmailOrNull(authHeader), id);

        Map<String, Object> ok = new HashMap<>();
        ok.put("message", "Flags dismissed");
        ok.put("cleared", cleared);
        return ResponseEntity.ok(ok);
    }

    @GetMapping("/audit")
    public ResponseEntity<?> audit(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        ResponseEntity<Map<String, Object>> denied = requireAdmin(authHeader);
        if (denied != null) return denied;
        return ResponseEntity.ok(moderationService.audit());
    }

    // ---------------- HELPERS ----------------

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