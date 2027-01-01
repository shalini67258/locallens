package com.locallens.backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// Decides whether a report belongs to a place, using the place hierarchy:
//   area (neighbourhood) < locality < city < district < state
// Names are compared as whole place names (never as pieces of text), spelling variants are accepted,
// and a state or city in the question must agree with the report. No database, so every level can be tested alone.
public final class PlaceMatcher {

    private PlaceMatcher() {
    }

    public static final double CITY_RADIUS_KM = 20;          // reports this close to a city's centre count as that city
    public static final double LOCALITY_CONTEXT_KM = 30;     // a locality's report must be this close to its city, or name it

    public static final Set<String> LEVELS = Set.of("all", "any", "area", "locality", "city", "district", "state", "nearby");

    private static final List<String> STATES = List.of(
        "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh", "Goa", "Gujarat", "Haryana",
        "Himachal Pradesh", "Jharkhand", "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya",
        "Mizoram", "Nagaland", "Odisha", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
        "Uttar Pradesh", "Uttarakhand", "West Bengal", "Delhi", "Jammu and Kashmir", "Ladakh", "Puducherry",
        "Chandigarh", "Andaman and Nicobar Islands", "Lakshadweep");

    // where a report is: its place text and (when known) its rounded map position
    public record Where(String area, Double lat, Double lng) {
    }

    // what is being asked for
    public record Query(String level, String name, String city, String district, String state,
                        Double lat, Double lng, int radiusKm) {
        public Query withCenter(double centerLat, double centerLng) {
            return new Query(level, name, city, district, state, centerLat, centerLng, radiusKm);
        }
    }

    // "Jagathgiri Gutta, Srinivas Nagar, ..., Telangana, 500055, India" -> the place names, without the pincode and country
    public static List<String> tokens(String area) {
        List<String> out = new ArrayList<>();
        if (area == null) return out;
        for (String part : area.split(",")) {
            String t = part.trim();
            if (t.isEmpty() || t.equalsIgnoreCase("India") || t.matches("\\d{5,6}")) continue;
            out.add(t);
        }
        return out;
    }

    public static boolean hasToken(List<String> tokens, String name) {
        for (String t : tokens) if (PlaceKey.same(t, name)) return true;
        return false;
    }

    public static boolean isStateName(String name) {
        for (String s : STATES) if (PlaceKey.same(s, name)) return true;
        return false;
    }

    public static boolean matches(Query q, Where w) {
        if (w == null) return false;
        if ("all".equals(q.level())) return true;

        List<String> tokens = tokens(w.area());
        switch (q.level()) {
            case "nearby":
                return q.lat() != null && q.lng() != null && GeoUtil.within(q.lat(), q.lng(), w.lat(), w.lng(), q.radiusKm());
            case "state":
                return hasToken(tokens, q.name());
            case "district":
                return hasToken(tokens, q.name()) && stateAgrees(q, tokens);
            case "city":
                return (hasToken(tokens, q.name()) || near(q, w, CITY_RADIUS_KM)) && stateAgrees(q, tokens);
            case "area":
            case "locality":
                return hasToken(tokens, q.name()) && stateAgrees(q, tokens) && cityAgrees(q, w, tokens);
            default:   // "any": free text such as a saved home city, matched as any place name in the report
                return hasToken(tokens, q.name()) || near(q, w, CITY_RADIUS_KM);
        }
    }

    // the middle of a city, found from reports that name it and have a map position (needs at least 3)
    public static double[] deriveCenter(List<Where> all, String name) {
        double lat = 0;
        double lng = 0;
        int n = 0;
        for (Where w : all) {
            if (!GeoUtil.validPoint(w.lat(), w.lng())) continue;
            if (hasToken(tokens(w.area()), name)) {
                lat += w.lat();
                lng += w.lng();
                n++;
            }
        }
        return n >= 3 ? new double[] {lat / n, lng / n} : null;
    }

    // one plain sentence saying how the reports were chosen
    public static String describe(Query q) {
        boolean cityLike = "city".equals(q.level()) || "any".equals(q.level());
        String center = cityLike && q.lat() != null
            ? ", plus reports within " + (int) CITY_RADIUS_KM + " km of its centre" : "";
        switch (q.level()) {
            case "all":
                return "all reports in India";
            case "nearby":
                return "reports within " + q.radiusKm() + " km of the chosen position";
            case "state":
                return "reports whose location names " + q.name();
            case "district":
                return "reports whose location names the district " + q.name();
            case "city":
                return "reports whose location names " + q.name() + center;
            case "area":
            case "locality":
                return "only reports whose location names " + q.name()
                    + (q.city() == null || q.city().isBlank() ? "" : " in " + q.city());
            default:
                return "reports whose location names " + q.name() + center;
        }
    }

    // ---------------- helpers ----------------

    private static boolean near(Query q, Where w, double km) {
        return q.lat() != null && q.lng() != null && GeoUtil.within(q.lat(), q.lng(), w.lat(), w.lng(), km);
    }

    // a state named in the question must not contradict the state named in the report
    private static boolean stateAgrees(Query q, List<String> tokens) {
        if (q.state() == null || q.state().isBlank()) return true;
        for (String t : tokens) {
            for (String s : STATES) {
                if (PlaceKey.same(t, s)) return PlaceKey.same(s, q.state());
            }
        }
        return true;   // the report names no state: nothing contradicts
    }

    // a locality only counts when its city agrees: named in the report, or close enough to the city
    private static boolean cityAgrees(Query q, Where w, List<String> tokens) {
        if (q.city() == null || q.city().isBlank()) return true;
        return hasToken(tokens, q.city()) || near(q, w, LOCALITY_CONTEXT_KM);
    }
}