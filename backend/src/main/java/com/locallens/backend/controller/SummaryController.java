package com.locallens.backend.controller;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.model.User;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.SummaryService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/summary")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class SummaryController {

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    // protects the free AI quota: 30 summaries per visitor every 10 minutes
    private static final int MAX_REQUESTS = 30;
    private static final long WINDOW_MS = 10 * 60 * 1000L;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    // GET /api/summary?mine=true   -> the summary for the logged-in user's registered city
    //                                 (no login or no city = All India, with flags telling the screen what to ask)
    // GET /api/summary?area=Hyderabad -> that place (kept for other screens)
    @GetMapping
    public ResponseEntity<Map<String, Object>> summary(
        @RequestParam(required = false) String area,
        @RequestParam(required = false) String mine,
        @RequestHeader(value = "Authorization", required = false) String authHeader,
        HttpServletRequest request
    ) {
        Map<String, Object> error = new HashMap<>();

        if (!allowed(clientId(request))) {
            error.put("error", "Too many requests. Please wait a few minutes and try again.");
            return ResponseEntity.status(429).body(error);
        }

        if ("true".equalsIgnoreCase(mine)) {
            String email = getEmailOrNull(authHeader);
            String city = "";
            if (email != null) {
                Optional<User> user = userRepository.findByEmail(email);
                if (user.isPresent() && user.get().getCity() != null) city = user.get().getCity().trim();
            }

            Map<String, Object> result = new HashMap<>(summaryService.summarize(city));
            result.put("loggedIn", email != null);
            result.put("hasCity", !city.isEmpty());
            return ResponseEntity.ok(result);
        }

        String a = area == null ? "" : area.trim();
        if (a.length() > 100) a = a.substring(0, 100);

        if (!SummaryService.isAll(a) && a.length() < 3) {
            error.put("error", "Type at least 3 letters of the place name");
            return ResponseEntity.status(400).body(error);
        }

        return ResponseEntity.ok(summaryService.summarize(a));
    }

    private String getEmailOrNull(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            return jwtUtil.extractEmail(authHeader.substring(7));
        } catch (Exception e) {
            return null;
        }
    }

    private String clientId(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private boolean allowed(String id) {
        if (hits.size() > 5000) hits.clear();

        long now = System.currentTimeMillis();
        Deque<Long> queue = hits.computeIfAbsent(id, k -> new ArrayDeque<>());
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst() < now - WINDOW_MS) queue.pollFirst();
            if (queue.size() >= MAX_REQUESTS) return false;
            queue.addLast(now);
            return true;
        }
    }
}