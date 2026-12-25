package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.locallens.backend.service.VoteRules.Result;

class VoteRulesTest {

    @Test
    void aFirstVoteIsAdded() {
        assertEquals(Result.ADD, VoteRules.decide("confirm", null, false));
        assertEquals(Result.ADD, VoteRules.decide("deny", null, false));
    }

    @Test
    void aNewVoteIsStillAllowedAfterTheDecision() {
        assertEquals(Result.ADD, VoteRules.decide("confirm", null, true));
    }

    @Test
    void theOtherButtonSwitchesTheVote() {
        assertEquals(Result.SWITCH, VoteRules.decide("deny", "confirm", false));
        assertEquals(Result.SWITCH, VoteRules.decide("confirm", "deny", false));
    }

    @Test
    void theSameButtonAgainTakesTheVoteBack() {
        assertEquals(Result.RETRACT, VoteRules.decide("confirm", "confirm", false));
        assertEquals(Result.RETRACT, VoteRules.decide("deny", "deny", false));
    }

    @Test
    void existingVotesAreLockedAfterTheDecision() {
        assertEquals(Result.LOCKED, VoteRules.decide("deny", "confirm", true));
        assertEquals(Result.LOCKED, VoteRules.decide("confirm", "confirm", true));
    }

    @Test
    void decidedMeansThreeAndMoreThanTheOtherSide() {
        assertTrue(VoteRules.decided(3, 0));
        assertTrue(VoteRules.decided(0, 3));
        assertTrue(VoteRules.decided(5, 4));
        assertFalse(VoteRules.decided(2, 0));
        assertFalse(VoteRules.decided(3, 3));
        assertFalse(VoteRules.decided(2, 2));
        assertFalse(VoteRules.decided(0, 0));
    }
}