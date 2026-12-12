package com.locallens.backend.controller;

import java.util.HashMap;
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

import com.locallens.backend.model.User;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.security.JwtUtil;

@RestController
@RequestMapping("/api/user")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class UserController {

    private static final String SESSION_MESSAGE = "Your session is out of date. Please log in again.";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    // Who am I? (name, email, saved city)
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            System.out.println("USER-API /me: no valid token was sent");
            response.put("error", "Please login");
            return ResponseEntity.status(401).body(response);
        }

        Optional<User> user = findUser(email);
        System.out.println("USER-API /me: token email='" + email + "' found in database=" + user.isPresent());
        if (user.isEmpty()) {
            response.put("error", SESSION_MESSAGE);
            return ResponseEntity.status(401).body(response);
        }

        response.put("name", user.get().getName());
        response.put("email", user.get().getEmail());
        response.put("city", user.get().getCity());
        return ResponseEntity.ok(response);
    }

    // Save the user's city permanently in the database
    @PutMapping("/city")
    public ResponseEntity<Map<String, Object>> updateCity(
        @RequestBody Map<String, String> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            response.put("error", "Please login");
            return ResponseEntity.status(401).body(response);
        }

        String city = body.get("city") == null ? "" : body.get("city").trim();
        if (city.isEmpty() || city.length() > 100) {
            response.put("error", "Enter a city (1 to 100 characters)");
            return ResponseEntity.status(400).body(response);
        }

        Optional<User> found = findUser(email);
        System.out.println("USER-API /city: token email='" + email + "' found in database=" + found.isPresent());
        if (found.isEmpty()) {
            response.put("error", SESSION_MESSAGE);
            return ResponseEntity.status(401).body(response);
        }

        User user = found.get();
        user.setCity(city);
        userRepository.save(user);

        response.put("city", city);
        return ResponseEntity.ok(response);
    }

    // exact match first; if that fails, ignore upper/lower case and stray spaces
    private Optional<User> findUser(String email) {
        Optional<User> exact = userRepository.findByEmail(email);
        if (exact.isPresent()) return exact;

        String wanted = email.trim().toLowerCase();
        for (User u : userRepository.findAll()) {
            if (u.getEmail() != null && u.getEmail().trim().toLowerCase().equals(wanted)) {
                return Optional.of(u);
            }
        }
        return Optional.empty();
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