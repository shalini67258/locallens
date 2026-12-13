package com.locallens.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

// A public, anonymous id for a member. It is made from the email but cannot be turned back into it,
// so the app can link to a member's public profile without ever sending the email address.
public final class MemberId {

    private MemberId() {
    }

    private static final String SALT = "locallens-member-v1:";

    public static String of(String email) {
        if (email == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((SALT + email.trim().toLowerCase()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (Exception e) {
            return "";
        }
    }
}