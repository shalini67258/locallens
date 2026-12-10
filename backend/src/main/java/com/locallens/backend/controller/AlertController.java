package com.locallens.backend.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.model.AlertLog;
import com.locallens.backend.model.AlertPreference;
import com.locallens.backend.model.User;
import com.locallens.backend.repository.AlertLogRepository;
import com.locallens.backend.repository.AlertPreferenceRepository;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AlertService;

@RestController
@RequestMapping("/api/alerts")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class AlertController {

    @Autowired
    private AlertPreferenceRepository preferenceRepository;

    @Autowired
    private AlertLogRepository logRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    // my alert settings
    @GetMapping("/preferences")
    public ResponseEntity<Map<String, Object>> getPreferences(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        if (email == null) return unauthorized();

        Optional<User> user = userRepository.findByEmail(email);

        Map<String, Object> response = new HashMap<>();
        response.put("enabled", preferenceRepository.findById(email).map(AlertPreference::isEnabled).orElse(true));
        response.put("email", email);
        response.put("city", user.isPresent() && user.get().getCity() != null ? user.get().getCity() : "");
        response.put("maxPerDay", AlertService.MAX_ALERTS_PER_USER_PER_DAY);
        return ResponseEntity.ok(response);
    }

    // switch alerts on or off
    @PutMapping("/preferences")
    public ResponseEntity<Map<String, Object>> updatePreferences(
        @RequestBody Map<String, Object> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        if (email == null) return unauthorized();

        if (!(body.get("enabled") instanceof Boolean enabled)) {
            Map<String, Object> error = new HashMap<>();
            error.put("error", "\"enabled\" must be true or false");
            return ResponseEntity.status(400).body(error);
        }

        AlertPreference pref = preferenceRepository.findById(email).orElseGet(() -> {
            AlertPreference created = new AlertPreference();
            created.setUserEmail(email);
            return created;
        });
        pref.setEnabled(enabled);
        preferenceRepository.save(pref);

        Map<String, Object> response = new HashMap<>();
        response.put("enabled", pref.isEnabled());
        return ResponseEntity.ok(response);
    }

    // the last alerts sent to me
    @GetMapping("/history")
    public ResponseEntity<List<Map<String, Object>>> history(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        if (email == null) return ResponseEntity.status(401).body(new ArrayList<>());

        List<Map<String, Object>> list = new ArrayList<>();
        for (AlertLog a : logRepository.findTop10ByRecipientEmailOrderBySentAtDesc(email)) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", a.getId());
            item.put("category", a.getCategory());
            item.put("area", a.getAreaLabel());
            item.put("channel", a.getChannel());
            item.put("sentAt", a.getSentAt());
            list.add(item);
        }
        return ResponseEntity.ok(list);
    }

    private ResponseEntity<Map<String, Object>> unauthorized() {
        Map<String, Object> error = new HashMap<>();
        error.put("error", "Please login");
        return ResponseEntity.status(401).body(error);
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