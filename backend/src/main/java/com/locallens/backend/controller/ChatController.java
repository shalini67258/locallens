package com.locallens.backend.controller;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.service.ChatService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/chat")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class ChatController {

    @Autowired
    private ChatService chatService;

    // Protects the free AI quota: at most 20 questions per visitor every 10 minutes
    private static final int MAX_QUESTIONS = 20;
    private static final long WINDOW_MS = 10 * 60 * 1000L;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    @PostMapping
    public ResponseEntity<Map<String, Object>> chat(
        @RequestBody Map<String, String> body,
        HttpServletRequest request
    ) {
        Map<String, Object> error = new HashMap<>();

        String message = body.get("message") == null ? "" : body.get("message").trim();
        if (message.isEmpty()) {
            error.put("error", "Please type a question");
            return ResponseEntity.status(400).body(error);
        }
        if (message.length() > 300) {
            error.put("error", "Question is too long (max 300 characters)");
            return ResponseEntity.status(400).body(error);
        }

        if (!allowed(clientId(request))) {
            error.put("error", "You are asking too fast. Please wait a few minutes and try again.");
            return ResponseEntity.status(429).body(error);
        }

        String previous = body.get("previous") == null ? "" : body.get("previous").trim();
        if (previous.length() > 300) previous = previous.substring(0, 300);

        String city = body.get("city") == null ? "" : body.get("city").trim();
        if (city.length() > 100) city = city.substring(0, 100);

        return ResponseEntity.ok(chatService.ask(message, previous, city));
    }

    private String clientId(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private boolean allowed(String id) {
        if (hits.size() > 5000) hits.clear(); // keep memory bounded

        long now = System.currentTimeMillis();
        Deque<Long> queue = hits.computeIfAbsent(id, k -> new ArrayDeque<>());
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst() < now - WINDOW_MS) queue.pollFirst();
            if (queue.size() >= MAX_QUESTIONS) return false;
            queue.addLast(now);
            return true;
        }
    }
}
