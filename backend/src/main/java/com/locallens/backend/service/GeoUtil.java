package com.locallens.backend.service;

import java.util.Set;

// Distance and position helpers with no database, so every rule can be tested.
public final class GeoUtil {

    private GeoUtil() {
    }

    // the only search radii offered to members
    public static final Set<Integer> RADII = Set.of(5, 10, 15, 25);

    // straight-line distance over the earth's surface, in km
    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * 6371.0 * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    public static double round(double value, int decimals) {
        double f = Math.pow(10, decimals);
        return Math.round(value * f) / f;
    }

    // a real position on earth ("0, 0" is what broken devices report, so it is refused)
    public static boolean validPoint(Double lat, Double lng) {
        if (lat == null || lng == null) return false;
        if (lat.isNaN() || lng.isNaN() || lat.isInfinite() || lng.isInfinite()) return false;
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return false;
        return !(lat == 0 && lng == 0);
    }

    // is the report at (pLat, pLng) inside the circle around (lat, lng)? Reports without a position never match.
    public static boolean within(double lat, double lng, Double pLat, Double pLng, double radiusKm) {
        return validPoint(pLat, pLng) && distanceKm(lat, lng, pLat, pLng) <= radiusKm;
    }

    // text that comes from the browser is only ever used as a short label
    public static String cleanLabel(String text) {
        if (text == null) return "";
        String t = text.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        return t.length() > 100 ? t.substring(0, 100).trim() : t;
    }
}