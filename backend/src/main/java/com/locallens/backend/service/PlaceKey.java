package com.locallens.backend.service;

import java.text.Normalizer;
import java.util.Locale;

// Turns place names into comparable keys, so "Jagathgiri Gutta" and "Jagadgirigutta" are recognised as the same place.
public final class PlaceKey {

    private PlaceKey() {
    }

    // "Greater Hyderabad Municipal Corporation" -> "hyderabad";  "Ward 128 Chintal" -> "chintal";  "Medchal-Malkajgiri" -> "medchalmalkajgiri"
    public static String key(String name) {
        if (name == null) return "";
        String s = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        s = s.replaceAll("\\b(greater|municipal corporation|municipality|corporation|mandal|taluk|tehsil|district|zone|ward\\s*\\d*|circle|division|urban|rural)\\b", " ");
        return s.replaceAll("[^a-z]", "");
    }

    // the same place? Spelling variants of longer names are accepted (1 or 2 letters different, same first letter).
    public static boolean same(String a, String b) {
        String x = key(a);
        String y = key(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;

        int len = Math.min(x.length(), y.length());
        if (len < 6) return false;                          // short names must match exactly
        if (x.charAt(0) != y.charAt(0)) return false;
        int allowed = len >= 10 ? 2 : 1;
        if (Math.abs(x.length() - y.length()) > allowed) return false;
        return distance(x, y) <= allowed;
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[b.length()];
    }
}