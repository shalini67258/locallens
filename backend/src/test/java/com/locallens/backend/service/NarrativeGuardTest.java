package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NarrativeGuardTest {

    private static final String SOURCE = "Place: Madhapur, Hyderabad\nIncidents: 2\n"
        + "1. [Power Cut] Madhapur: Power cut since 8 AM (2 reports)\n2. [Water] Madhapur: No water supply since morning";

    @Test
    void goodWordingIsAccepted() {
        assertTrue(NarrativeGuard.acceptable("Two incidents were reported: a power cut since 8 AM [1] and no water supply [2].", SOURCE, 2));
    }

    @Test
    void inventedPoliceAndInvestigationsAreRefused() {
        assertFalse(NarrativeGuard.acceptable("Police were informed about the power cut [1] and are investigating it.", SOURCE, 2));
    }

    @Test
    void aCitationOfAReportThatDoesNotExistIsRefused() {
        assertFalse(NarrativeGuard.acceptable("A power cut was reported in Madhapur [3] since morning.", SOURCE, 2));
    }

    @Test
    void aNumberFoundInNoReportIsRefused() {
        assertFalse(NarrativeGuard.acceptable("About 40 families lost power in Madhapur since morning [1].", SOURCE, 2));
    }

    @Test
    void aWordThatIsInTheReportsIsAllowed() {
        assertTrue(NarrativeGuard.acceptable("Police were called, the report says [1], and nothing more is known here.", SOURCE + " police were called", 2));
    }

    @Test
    void emptyOrTinyTextIsRefused() {
        assertFalse(NarrativeGuard.acceptable("ok", SOURCE, 2));
        assertFalse(NarrativeGuard.acceptable(null, SOURCE, 2));
    }
}