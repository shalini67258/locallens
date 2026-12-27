package com.locallens.backend.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.GeoUtil;
import com.locallens.backend.service.NearbyService;
import com.locallens.backend.service.RateLimiter;
import com.locallens.backend.service.SummaryService;

import jakarta.servlet.http.HttpServletRequest;

// Positions arrive in the REQUEST BODY (not the web address), are rounded, and are never stored or logged by LocalLens.
@RestController
@RequestMapping("/api/nearby")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class NearbyController {

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private NearbyService nearbyService;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private JwtUtil jwtUtil;

    private record Point(double lat, double lng, int radius) {
    }

    // the summary of everything within a radius of a position (no login needed)
    @PostMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        limit(request, "nearby", 40, 10 * 60 * 1000L);
        Point p = readPoint(body);
        return ResponseEntity.ok(summaryService.summarizeNear(
            p.lat(), p.lng(), p.radius(), GeoUtil.cleanLabel(text(body.get("label"))), GeoUtil.cleanLabel(text(body.get("city")))));
    }

    // "welcome to a new city": emails the summary once per city per 12 hours (login needed)
    @PostMapping("/arrival")
    public ResponseEntity<Map<String, Object>> arrival(
        @RequestBody Map<String, Object> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader,
        HttpServletRequest request
    ) {
        String email = requireLogin(authHeader);
        limit(request, "arrival", 20, 60 * 60 * 1000L);
        Point p = readPoint(body);
        return ResponseEntity.ok(nearbyService.arrival(
            email, p.lat(), p.lng(), text(body.get("city")), text(body.get("label")), p.radius()));
    }

    @GetMapping("/preferences")
    public ResponseEntity<Map<String, Object>> preferences(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(nearbyService.preferences(requireLogin(authHeader)));
    }

    @PutMapping("/preferences")
    public ResponseEntity<Map<String, Object>> setPreferences(
        @RequestBody Map<String, Object> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = requireLogin(authHeader);
        if (!(body.get("arrivalEmails") instanceof Boolean on)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "\"arrivalEmails\" must be true or false.");
        }
        return ResponseEntity.ok(nearbyService.setPreferences(email, on));
    }

    private Point readPoint(Map<String, Object> body) {
        Double lat = body.get("lat") instanceof Number n ? n.doubleValue() : null;
        Double lng = body.get("lng") instanceof Number n ? n.doubleValue() : null;
        if (!GeoUtil.validPoint(lat, lng)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That position is not valid.");
        }
        int radius = body.get("radiusKm") instanceof Number n ? n.intValue() : 10;
        if (!GeoUtil.RADII.contains(radius)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose 5, 10, 15 or 25 km.");
        }
        return new Point(lat, lng, radius);
    }

    private String text(Object o) {
        return o == null ? "" : o.toString();
    }

    private String requireLogin(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String email = jwtUtil.extractEmail(authHeader.substring(7));
                if (email != null) return email;
            } catch (Exception ignored) {
                // fall through to the 401
            }
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in.");
    }

    private void limit(HttpServletRequest request, String bucket, int max, long windowMs) {
        String forwarded = request.getHeader("X-Forwarded-For");
        String who = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        if (!rateLimiter.allow(bucket + ":" + who, max, windowMs)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.");
        }
    }
}