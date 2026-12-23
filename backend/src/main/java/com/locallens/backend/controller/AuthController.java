package com.locallens.backend.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.service.AuthService;
import com.locallens.backend.service.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class AuthController {

    private static final long HOUR_MS = 60 * 60 * 1000L;
    private static final long QUARTER_HOUR_MS = 15 * 60 * 1000L;

    @Autowired
    private AuthService authService;

    @Autowired
    private RateLimiter rateLimiter;

    // step 1 of sign-up: checks the details and emails a 6-digit code
    @PostMapping("/register/start")
    public ResponseEntity<Map<String, Object>> registerStart(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "signup", 30, HOUR_MS);
        return ResponseEntity.ok(authService.startSignup(
            body.get("name"), body.get("email"), body.get("password"), body.get("city")));
    }

    // step 2 of sign-up: the right code creates the account and logs you in
    @PostMapping("/register/verify")
    public ResponseEntity<Map<String, Object>> registerVerify(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "verify", 60, QUARTER_HOUR_MS);
        return ResponseEntity.ok(authService.verifySignup(body.get("email"), body.get("code")));
    }

    @PostMapping("/register/resend")
    public ResponseEntity<Map<String, Object>> registerResend(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "signup", 30, HOUR_MS);
        return ResponseEntity.ok(authService.resendSignup(body.get("email")));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "login", 60, QUARTER_HOUR_MS);
        return ResponseEntity.ok(authService.login(body.get("email"), body.get("password")));
    }

    // logout: the token stops working on the server, not only in the browser
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(authService.logout(authHeader));
    }

    // forgot password: emails a code
    @PostMapping("/forgot/start")
    public ResponseEntity<Map<String, Object>> forgotStart(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "reset", 30, HOUR_MS);
        return ResponseEntity.ok(authService.startReset(body.get("email")));
    }

    // forgot password: the right code sets the new password
    @PostMapping("/forgot/reset")
    public ResponseEntity<Map<String, Object>> forgotReset(@RequestBody Map<String, String> body, HttpServletRequest request) {
        limit(request, "verify", 60, QUARTER_HOUR_MS);
        return ResponseEntity.ok(authService.finishReset(body.get("email"), body.get("code"), body.get("newPassword")));
    }

    private void limit(HttpServletRequest request, String bucket, int max, long windowMs) {
        if (!rateLimiter.allow(bucket + ":" + clientId(request), max, windowMs)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests from your network. Please try again later.");
        }
    }

    private String clientId(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}