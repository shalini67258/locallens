package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GeoUtilTest {

    @Test
    void distancesAreRealistic() {
        double d = GeoUtil.distanceKm(17.385, 78.4867, 13.6288, 79.4192);
        assertTrue(d > 420 && d < 440);
        assertEquals(0, GeoUtil.distanceKm(17.4, 78.4, 17.4, 78.4));
    }

    @Test
    void roundingKeepsAboutAHundredMetres() {
        assertEquals(17.448, GeoUtil.round(17.44812345, 3));
        assertEquals(78.39, GeoUtil.round(78.3911, 2));
    }

    @Test
    void onlyRealPositionsAreValid() {
        assertTrue(GeoUtil.validPoint(17.4, 78.4));
        assertFalse(GeoUtil.validPoint(null, 78.4));
        assertFalse(GeoUtil.validPoint(17.4, null));
        assertFalse(GeoUtil.validPoint(91.0, 10.0));
        assertFalse(GeoUtil.validPoint(10.0, 181.0));
        assertFalse(GeoUtil.validPoint(Double.NaN, 10.0));
        assertFalse(GeoUtil.validPoint(10.0, Double.POSITIVE_INFINITY));
        assertFalse(GeoUtil.validPoint(0.0, 0.0));
    }

    @Test
    void radiusSearchUsesRealDistance() {
        assertTrue(GeoUtil.within(17.385, 78.4867, 17.43, 78.47, 10));
        assertFalse(GeoUtil.within(17.385, 78.4867, 17.43, 78.47, 5));
        assertFalse(GeoUtil.within(17.385, 78.4867, 17.4483, 78.3915, 10));
        assertTrue(GeoUtil.within(17.385, 78.4867, 17.4483, 78.3915, 15));
        assertFalse(GeoUtil.within(17.385, 78.4867, null, null, 25));
        assertFalse(GeoUtil.within(17.385, 78.4867, 13.6288, 79.4192, 25));
    }

    @Test
    void onlyFourRadiiAreAllowed() {
        assertTrue(GeoUtil.RADII.contains(5) && GeoUtil.RADII.contains(10) && GeoUtil.RADII.contains(15) && GeoUtil.RADII.contains(25));
        assertFalse(GeoUtil.RADII.contains(7));
        assertFalse(GeoUtil.RADII.contains(100));
    }

    @Test
    void labelsAreCleanAndShort() {
        assertEquals("Madhapur, Hyderabad", GeoUtil.cleanLabel("Madhapur,\nHyderabad\t "));
        assertTrue(GeoUtil.cleanLabel("x".repeat(150)).length() <= 100);
        assertEquals("", GeoUtil.cleanLabel(null));
    }
}