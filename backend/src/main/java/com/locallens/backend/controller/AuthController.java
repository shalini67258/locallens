package com.locallens.backend.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.service.AuthService;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class AuthController {

    @Autowired
    private AuthService authService;

    // step 1 of sign-up: checks the details and emails a 6-digit code
    @PostMapping("/register/start")
    public ResponseEntity<Map<String, Object>> registerStart(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.startSignup(
            body.get("name"), body.get("email"), body.get("password"), body.get("city")));
    }

    // step 2 of sign-up: the right code creates the account and logs you in
    @PostMapping("/register/verify")
    public ResponseEntity<Map<String, Object>> registerVerify(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.verifySignup(body.get("email"), body.get("code")));
    }

    @PostMapping("/register/resend")
    public ResponseEntity<Map<String, Object>> registerResend(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.resendSignup(body.get("email")));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.login(body.get("email"), body.get("password")));
    }

    // forgot password: emails a code
    @PostMapping("/forgot/start")
    public ResponseEntity<Map<String, Object>> forgotStart(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.startReset(body.get("email")));
    }

    // forgot password: the right code sets the new password
    @PostMapping("/forgot/reset")
    public ResponseEntity<Map<String, Object>> forgotReset(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.finishReset(body.get("email"), body.get("code"), body.get("newPassword")));
    }
}