package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PostRulesTest {

    @Test
    void onlyTheRealAuthorIsTheOwner() {
        assertTrue(PostRules.isOwner("a@gmail.com", "A@Gmail.com"));
        assertFalse(PostRules.isOwner("a@gmail.com", "b@gmail.com"));
        assertFalse(PostRules.isOwner(null, "b@gmail.com"));
        assertFalse(PostRules.isOwner("a@gmail.com", null));
    }

    @Test
    void nobodyCanEditAnAnonymousPost() {
        assertFalse(PostRules.isOwner("anonymous", "anonymous"));
        assertFalse(PostRules.isOwner("anonymous", "b@gmail.com"));
    }

    @Test
    void anUntouchedReportCanBeEdited() {
        assertNull(PostRules.editBlockReason(0, 0, 0, 0));
    }

    @Test
    void anyResponseBlocksEditing() {
        assertNotNull(PostRules.editBlockReason(1, 0, 0, 0));
        assertNotNull(PostRules.editBlockReason(0, 1, 0, 0));
        assertNotNull(PostRules.editBlockReason(0, 0, 1, 0));
        assertNotNull(PostRules.editBlockReason(0, 0, 0, 1));
    }

    @Test
    void aGoodReportIsValid() {
        assertNull(PostRules.validate("Water supply stopped since morning", "Water", "Madhapur, Hyderabad"));
    }

    @Test
    void badReportsAreRefused() {
        assertNotNull(PostRules.validate("short", "Water", "Madhapur"));
        assertNotNull(PostRules.validate("x".repeat(501), "Water", "Madhapur"));
        assertNotNull(PostRules.validate("Water supply stopped since morning", "Nonsense", "Madhapur"));
        assertNotNull(PostRules.validate("Water supply stopped since morning", "Water", "  "));
        assertNotNull(PostRules.validate("Water supply stopped since morning", "Water", "x".repeat(256)));
    }
}