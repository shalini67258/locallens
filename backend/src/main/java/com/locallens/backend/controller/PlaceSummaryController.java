package com.locallens.backend.controller;

import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.service.GeoUtil;
import com.locallens.backend.service.PlaceKey;
import com.locallens.backend.service.PlaceMatcher.Query;
import com.locallens.backend.service.RateLimiter;
import com.locallens.backend.service.SummaryService;

import jakarta.servlet.http.HttpServletRequest;

// A summary for one exact level of the place hierarchy. A position, when sent, is rounded to about 1 km,
// used only to tell same-named places apart, and never stored.
@RestController
@RequestMapping("/api/summary/place")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class PlaceSummaryController {

    private static final Set<String> LEVELS = Set.of("area", "locality", "city", "district", "state");

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private RateLimiter rateLimiter;

    @PostMapping
    public ResponseEntity<Map<String, Object>> place(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        String who = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        if (!rateLimiter.allow("place:" + who, 60, 10 * 60 * 1000L)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.");
        }

        String level = text(body.get("level")).trim().toLowerCase();
        if (!LEVELS.contains(level)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a level: area, locality, city, district or state.");
        }
        String name = GeoUtil.cleanLabel(text(body.get("name")));
        if (PlaceKey.key(name).length() < 3) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a place name.");
        }

        Double lat = body.get("lat") instanceof Number a ? GeoUtil.round(a.doubleValue(), 2) : null;
        Double lng = body.get("lng") instanceof Number b ? GeoUtil.round(b.doubleValue(), 2) : null;
        if (!GeoUtil.validPoint(lat, lng)) {
            lat = null;
            lng = null;
        }

        Query q = new Query(level, name,
            GeoUtil.cleanLabel(text(body.get("city"))),
            GeoUtil.cleanLabel(text(body.get("district"))),
            GeoUtil.cleanLabel(text(body.get("state"))),
            lat, lng, 0);
        return ResponseEntity.ok(summaryService.summarizePlace(q));
    }

    private String text(Object o) {
        return o == null ? "" : o.toString();
    }
}