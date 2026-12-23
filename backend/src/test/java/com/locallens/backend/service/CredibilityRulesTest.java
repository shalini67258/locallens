package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.locallens.backend.service.CredibilityRules.Credit;
import com.locallens.backend.service.CredibilityRules.Evidence;
import com.locallens.backend.service.CredibilityRules.Part;
import com.locallens.backend.service.CredibilityRules.Result;

class CredibilityRulesTest {

    private Evidence ev(int tc, int td, int rej, int rem, int sus, int cv, int wv, int com, int age) {
        return new Evidence(tc, td, rej, rem, sus, cv, wv, com, age);
    }

    @Test
    void aNewMemberIsNotRated() {
        Result r = CredibilityRules.evaluate(ev(0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertNull(r.score());
        assertEquals("Not rated yet", r.label());
    }

    @Test
    void oneRejectedReportNeverProducesAScoreOrABadLabel() {
        Result r = CredibilityRules.evaluate(ev(0, 0, 1, 0, 0, 0, 0, 0, 0));
        assertNull(r.score());
        assertEquals("Not rated yet", r.label());
    }

    @Test
    void confirmedReportsRaiseTheScore() {
        assertEquals(68, CredibilityRules.evaluate(ev(3, 0, 0, 0, 0, 0, 0, 0, 0)).score());
        Result five = CredibilityRules.evaluate(ev(5, 0, 0, 0, 0, 0, 0, 0, 0));
        assertEquals(80, five.score());
        assertEquals("Reliable", five.label());
    }

    @Test
    void aFullRecordIsHighlyReliable() {
        Result r = CredibilityRules.evaluate(ev(5, 0, 0, 0, 0, 10, 0, 10, 150));
        assertEquals(100, r.score());
        assertEquals("Highly reliable", r.label());
    }

    @Test
    void confirmedReportPointsAreCapped() {
        assertEquals(80, CredibilityRules.evaluate(ev(20, 0, 0, 0, 0, 0, 0, 0, 0)).score());
    }

    @Test
    void oneRejectedReportAmongGoodOnesIsNotAWarning() {
        Result r = CredibilityRules.evaluate(ev(2, 0, 1, 0, 0, 0, 0, 0, 0));
        assertEquals(54, r.score());
        assertEquals("Building a record", r.label());
    }

    @Test
    void severalRejectedReportsNeedCaution() {
        Result r = CredibilityRules.evaluate(ev(0, 0, 3, 0, 0, 0, 0, 0, 0));
        assertEquals(26, r.score());
        assertEquals("Needs caution", r.label());
    }

    @Test
    void aMixedRecordIsNotLabelledAsCaution() {
        Result r = CredibilityRules.evaluate(ev(1, 0, 2, 0, 0, 0, 0, 0, 0));
        assertEquals(40, r.score());
        assertEquals("Mixed record", r.label());
    }

    @Test
    void moderatorRemovalsWeighMore() {
        Result r = CredibilityRules.evaluate(ev(0, 0, 1, 2, 0, 0, 0, 0, 0));
        assertEquals(12, r.score());
        assertEquals("Needs caution", r.label());
    }

    @Test
    void aSingleWrongVoteCostsNothing() {
        assertEquals(68, CredibilityRules.evaluate(ev(3, 0, 0, 0, 0, 0, 1, 0, 0)).score());
        assertEquals(67, CredibilityRules.evaluate(ev(3, 0, 0, 0, 0, 0, 2, 0, 0)).score());
        assertEquals(63, CredibilityRules.evaluate(ev(3, 0, 0, 0, 0, 0, 40, 0, 0)).score());
    }

    @Test
    void aiSuspicionAloneNeverRatesAnyone() {
        assertNull(CredibilityRules.evaluate(ev(0, 0, 0, 0, 50, 0, 0, 0, 0)).score());
        assertEquals(70, CredibilityRules.evaluate(ev(5, 0, 0, 0, 50, 0, 0, 0, 0)).score());
    }

    @Test
    void thePartsAddUpToTheScore() {
        Result r = CredibilityRules.evaluate(ev(5, 1, 1, 0, 2, 6, 3, 4, 65));
        int sum = 0;
        for (Part p : r.parts()) sum += p.points();
        assertEquals(50 + sum, r.score());
    }

    @Test
    void theSameNeighboursCanHelpAtMostTwoReports() {
        List<String> abc = List.of("a", "b", "c");
        Credit c = CredibilityRules.credit(List.of(abc, abc, abc), s -> true);
        assertEquals(2, c.credited());
        assertEquals(1, c.discounted());
    }

    @Test
    void aBrandNewConfirmerMakesTheReportCountLess() {
        Credit c = CredibilityRules.credit(List.of(List.of("a", "b", "c")), s -> !s.equals("c"));
        assertEquals(0, c.credited());
        assertEquals(1, c.discounted());
    }

    @Test
    void freshConfirmersCountInFullAgain() {
        List<String> abc = List.of("a", "b", "c");
        Credit c = CredibilityRules.credit(List.of(abc, abc, List.of("a", "b", "c", "d", "e", "f")), s -> true);
        assertEquals(3, c.credited());
        assertEquals(0, c.discounted());
    }

    @Test
    void oneAccountIsStillOneConfirmer() {
        Credit c = CredibilityRules.credit(List.of(List.of("a", "a", "a")), s -> true);
        assertEquals(0, c.credited());
        assertTrue(c.discounted() == 1);
    }
}