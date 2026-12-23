package com.locallens.backend.controller;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AvatarService;
import com.locallens.backend.service.MemberId;
import com.locallens.backend.service.ProfileService;
import com.locallens.backend.service.RateLimiter;

@RestController
@RequestMapping("/api/profile")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class ProfileController {

    @Autowired
    private ProfileService profileService;

    @Autowired
    private AvatarService avatarService;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private JwtUtil jwtUtil;

    // anyone can open a member's public profile (no login needed)
    @GetMapping("/{memberId}")
    public ResponseEntity<Map<String, Object>> publicProfile(
        @PathVariable String memberId,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(profileService.publicProfile(memberId, getEmailOrNull(authHeader)));
    }

    // my own profile, with my settings
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = requireLogin(authHeader);
        profileService.ensure(email);
        return ResponseEntity.ok(profileService.publicProfile(MemberId.of(email), email));
    }

    @PutMapping("/me")
    public ResponseEntity<Map<String, Object>> update(
        @RequestBody Map<String, Object> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = requireLogin(authHeader);
        Boolean showBatch = body.get("showBatch") instanceof Boolean b ? b : null;
        Boolean showFullName = body.get("showFullName") instanceof Boolean b ? b : null;
        return ResponseEntity.ok(profileService.updateSettings(email, body.get("batchYear"), showBatch, showFullName));
    }

    @PostMapping("/me/picture")
    public ResponseEntity<Map<String, Object>> uploadPicture(
        @RequestParam("file") MultipartFile file,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) throws java.io.IOException {
        String email = requireLogin(authHeader);
        if (!rateLimiter.allow("avatar:" + email, 10, 60 * 60 * 1000L)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many picture changes. Please try again later.");
        }
        avatarService.save(MemberId.of(email), file.getBytes());
        return ResponseEntity.ok(profileService.publicProfile(MemberId.of(email), email));
    }

    @DeleteMapping("/me/picture")
    public ResponseEntity<Map<String, Object>> deletePicture(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = requireLogin(authHeader);
        avatarService.delete(MemberId.of(email));
        return ResponseEntity.ok(profileService.publicProfile(MemberId.of(email), email));
    }

    // the picture itself; the member id is a random-looking code, never an email
    @GetMapping("/picture/{memberId}")
    public ResponseEntity<byte[]> picture(@PathVariable String memberId) {
        byte[] data = avatarService.read(memberId);
        if (data == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
            .contentType(MediaType.IMAGE_JPEG)
            .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS).cachePublic())
            .body(data);
    }

    private String requireLogin(String authHeader) {
        String email = getEmailOrNull(authHeader);
        if (email == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in.");
        return email;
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