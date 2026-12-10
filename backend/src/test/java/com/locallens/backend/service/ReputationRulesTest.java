package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReputationRulesTest {

    @Test
    void aReportIsTrustedWhenThreePeopleConfirmAndMoreConfirmThanDeny() {
        assertTrue(ReputationRules.isTrusted(3, 0));
        assertTrue(ReputationRules.isTrusted(5, 2));
        assertFalse(ReputationRules.isTrusted(2, 0));
        assertFalse(ReputationRules.isTrusted(3, 3));
        assertFalse(ReputationRules.isTrusted(3, 4));
    }

    @Test
    void aReportIsRejectedWhenThreePeopleDenyAndMoreDenyThanConfirm() {
        assertTrue(ReputationRules.isRejected(0, 3));
        assertTrue(ReputationRules.isRejected(1, 4));
        assertFalse(ReputationRules.isRejected(0, 2));
        assertFalse(ReputationRules.isRejected(3, 3));
    }

    @Test
    void levelsStartAtTheRightPoints() {
        assertEquals(0, ReputationRules.levelIndex(0));
        assertEquals(0, ReputationRules.levelIndex(19));
        assertEquals(1, ReputationRules.levelIndex(20));      // Neighbour
        assertEquals(2, ReputationRules.levelIndex(60));      // Contributor
        assertEquals(4, ReputationRules.levelIndex(400));     // Trusted Reporter
        assertEquals(6, ReputationRules.levelIndex(99999));   // Local Legend
    }

    @Test
    void thePerkLevelsMatchTheLevelTable() {
        assertEquals(20, ReputationRules.LEVEL_POINTS[ReputationRules.MIN_LEVEL_TO_FLAG - 1]);
        assertEquals(400, ReputationRules.LEVEL_POINTS[ReputationRules.TRUSTED_LEVEL - 1]);
    }

    @Test
    void penaltiesAreNegativeAndRewardsArePositive() {
        assertTrue(ReputationRules.TRUSTED_REPORT > 0);
        assertTrue(ReputationRules.CORRECT_VOTE > 0);
        assertTrue(ReputationRules.REJECTED_REPORT < 0);
        assertTrue(ReputationRules.SUSPICIOUS_REPORT < 0);
    }
}