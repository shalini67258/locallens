package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.locallens.backend.service.PlaceMatcher.Query;
import com.locallens.backend.service.PlaceMatcher.Where;

// Every level of the place hierarchy, tested on its own.
class PlaceMatcherTest {

    static final Map<String, Where> ALL = new LinkedHashMap<>();

    static {
        ALL.put("H1", new Where("Jagathgiri Gutta, Srinivas Nagar, Ward 128 Chintal, Greater Hyderabad Municipal Corporation North Zone, Hyderabad, Quthbullapur mandal, Medchal–Malkajgiri, Telangana, 500055, India", 17.4907, 78.4283));
        ALL.put("H2", new Where("Makhdoom Nagar, Balanagar, Hyderabad, Medchal–Malkajgiri, Telangana, 500037, India", 17.4745, 78.4410));
        ALL.put("H3", new Where("Madhapur, Serilingampalle mandal, Hyderabad, Telangana, 500081, India", 17.4483, 78.3915));
        ALL.put("H4", new Where("Kondapur, Serilingampally mandal, Ranga Reddy, Telangana, 500084, India", 17.4617, 78.3567));
        ALL.put("H5", new Where("Gandhi Nagar, Musheerabad, Hyderabad, Telangana, 500080, India", 17.4100, 78.4900));
        ALL.put("W1", new Where("Gandhi Nagar, Hanamkonda, Warangal, Telangana, 506001, India", 17.98, 79.59));
        ALL.put("G1", new Where("Gandhi Nagar, Gandhinagar, Gujarat, 382010, India", 23.2156, 72.6369));
        ALL.put("T1", new Where("Tirupati, Tirupati Urban mandal, Tirupati, Andhra Pradesh, 517501, India", 13.6288, 79.4192));
        ALL.put("T2", new Where("Renigunta, Renigunta mandal, Tirupati, Andhra Pradesh, 517520, India", 13.6489, 79.5086));
        ALL.put("N1", new Where("Nalgonda, Nalgonda mandal, Nalgonda, Telangana, 508001, India", 17.05, 79.27));
        ALL.put("L1", new Where("Jaga Khera, Kalli Paschim, Sarojani Nagar, Lucknow, Uttar Pradesh, 226025, India", 26.70, 80.82));
        ALL.put("B1", new Where("Cooke Town, Bengaluru North City Corporation, Bengaluru, Karnataka, 560084, India", 13.0, 77.6));
        ALL.put("U", new Where("Madhapur, Hyderabad, Telangana, India", null, null));
    }

    private String hits(Query q) {
        List<String> out = new ArrayList<>();
        ALL.forEach((k, w) -> {
            if (PlaceMatcher.matches(q, w)) out.add(k);
        });
        return String.join(",", out);
    }

    private Query q(String level, String name, String city, String state, Double lat, Double lng, int radius) {
        return new Query(level, name, city, "", state, lat, lng, radius);
    }

    @Test
    void spellingVariantsAreTheSamePlace() {
        assertTrue(PlaceKey.same("Magdoom Nagar", "Makhdoom Nagar"));
        assertTrue(PlaceKey.same("Magdoom Nagar", "Maqdoom Nagar"));
        assertTrue(PlaceKey.same("Jagadgirigutta", "Jagathgiri Gutta"));
        assertTrue(PlaceKey.same("Madhapur", "Madapur"));
        assertTrue(PlaceKey.same("Greater Hyderabad Municipal Corporation", "Hyderabad"));
        assertTrue(PlaceKey.same("Hi-Tech City", "Hitech City"));
    }

    @Test
    void differentPlacesAreNotMixedUp() {
        assertFalse(PlaceKey.same("Kondapur", "Kothapet"));
        assertFalse(PlaceKey.same("Hyderabad", "Secunderabad"));
        assertFalse(PlaceKey.same("Madhapur", "Gachibowli"));
        assertFalse(PlaceKey.same("Pune", "Puna"));
    }

    @Test
    void tokensDropThePincodeAndCountry() {
        List<String> tokens = PlaceMatcher.tokens(ALL.get("H1").area());
        assertFalse(tokens.contains("India"));
        assertFalse(tokens.contains("500055"));
        assertTrue(tokens.contains("Hyderabad"));
    }

    @Test
    void localityMagdoomNagarShowsOnlyMagdoomNagar() {
        assertEquals("H2", hits(q("locality", "Magdoom Nagar", "Hyderabad", "Telangana", null, null, 0)));
    }

    @Test
    void localityJagadgiriguttaShowsOnlyJagathgiriGutta() {
        assertEquals("H1", hits(q("locality", "Jagadgirigutta", "Hyderabad", "Telangana", null, null, 0)));
    }

    @Test
    void localityMadhapurShowsItsOwnReports() {
        assertEquals("H3,U", hits(q("locality", "Madhapur", "Hyderabad", "Telangana", null, null, 0)));
    }

    @Test
    void areaNeighbourhoodShowsOnlyThatNeighbourhood() {
        assertEquals("H1", hits(q("area", "Srinivas Nagar", "Hyderabad", "Telangana", null, null, 0)));
    }

    @Test
    void sameNamedLocalityDoesNotPullInOtherCities() {
        assertEquals("H5", hits(q("locality", "Gandhi Nagar", "Hyderabad", "Telangana", 17.385, 78.4867, 0)));
    }

    @Test
    void cityHyderabadByNameAndByCentre() {
        assertEquals("H1,H2,H3,H5,U", hits(q("city", "Hyderabad", "", "Telangana", null, null, 0)));
        assertEquals("H1,H2,H3,H4,H5,U", hits(q("city", "Hyderabad", "", "Telangana", 17.385, 78.4867, 0)));
    }

    @Test
    void aCityCentreIsLearnedFromReportsThatNameIt() {
        List<Where> pool = new ArrayList<>(ALL.values());
        double[] c = PlaceMatcher.deriveCenter(pool, "Hyderabad");
        assertNotNull(c);
        assertTrue(Math.abs(c[0] - 17.45) < 0.05 && Math.abs(c[1] - 78.43) < 0.05);
        assertNull(PlaceMatcher.deriveCenter(List.of(ALL.get("H1"), ALL.get("H2")), "Hyderabad"));
        Query withCenter = q("city", "Hyderabad", "", "", null, null, 0).withCenter(c[0], c[1]);
        assertEquals("H1,H2,H3,H4,H5,U", hits(withCenter));
    }

    @Test
    void cityTirupatiAndWrongStateAreKeptApart() {
        assertEquals("T1,T2", hits(q("city", "Tirupati", "", "Andhra Pradesh", null, null, 0)));
        assertEquals("", hits(q("city", "Hyderabad", "", "Andhra Pradesh", null, null, 0)));
    }

    @Test
    void districtShowsOnlyThatDistrict() {
        assertEquals("H1,H2", hits(q("district", "Medchal-Malkajgiri", "", "Telangana", null, null, 0)));
    }

    @Test
    void stateShowsOnlyThatState() {
        assertEquals("H1,H2,H3,H4,H5,W1,N1,U", hits(q("state", "Telangana", "", "", null, null, 0)));
        assertEquals("G1", hits(q("state", "Gujarat", "", "", null, null, 0)));
    }

    @Test
    void nearbyUsesRealDistanceAndSkipsUnplacedReports() {
        assertEquals("H3,H4", hits(q("nearby", "", "", "", 17.4483, 78.3915, 5)));
        assertEquals("H1,H2,H3,H4", hits(q("nearby", "", "", "", 17.4483, 78.3915, 10)));
    }

    @Test
    void theHierarchyIsNested() {
        int locality = hits(q("locality", "Madhapur", "Hyderabad", "Telangana", null, null, 0)).split(",").length;
        int city = hits(q("city", "Hyderabad", "", "Telangana", 17.385, 78.4867, 0)).split(",").length;
        int state = hits(q("state", "Telangana", "", "", null, null, 0)).split(",").length;
        assertTrue(locality <= city && city <= state);
    }

    @Test
    void allMatchesEverythingAndAnyMatchesByName() {
        assertEquals(13, hits(q("all", "", "", "", null, null, 0)).split(",").length);
        assertEquals("H1,H2,H3,H4,H5,W1,N1,U", hits(q("any", "Telangana", "", "", null, null, 0)));
    }

    @Test
    void sectionsGroupTheCategories() {
        assertEquals("alerts", SummarySections.sectionOf("Emergency"));
        assertEquals("alerts", SummarySections.sectionOf("Flood"));
        assertEquals("traffic", SummarySections.sectionOf("Traffic"));
        assertEquals("traffic", SummarySections.sectionOf("Road Issue"));
        assertEquals("events", SummarySections.sectionOf("Event"));
        assertEquals("publicIssues", SummarySections.sectionOf("Water"));
        assertEquals("publicIssues", SummarySections.sectionOf("Brand New"));
        assertEquals("publicIssues", SummarySections.sectionOf(null));
    }

    @Test
    void describeSaysHowReportsWereChosen() {
        assertTrue(PlaceMatcher.describe(q("locality", "Magdoom Nagar", "Hyderabad", "", null, null, 0)).contains("Magdoom Nagar in Hyderabad"));
        assertTrue(PlaceMatcher.isStateName("Telangana"));
        assertFalse(PlaceMatcher.isStateName("Hyderabad"));
    }
}