package com.locallens.backend.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Checks AI wording against the reports it was given. If anything looks invented, the AI text is thrown away
// and the plain, report-by-report summary is shown instead.
public final class NarrativeGuard {

    private NarrativeGuard() {
    }

    private static final Pattern CITATION = Pattern.compile("\\[(\\d{1,2})\\]");
    private static final Pattern NUMBER = Pattern.compile("\\d+");

    // things the AI likes to add that no report said
    private static final List<String> INVENTED = List.of(
        "police", "authorities", "fire brigade", "firefighter", "investigat", "arrest", "ambulance",
        "officials", "rescue team", "government", "municipal");

    // narrative = the AI's text; source = the exact reports text it was given; citable = how many numbered reports exist
    public static boolean acceptable(String narrative, String source, int citable) {
        if (narrative == null) return false;
        String text = narrative.trim();
        if (text.length() < 20 || text.length() > 900) return false;

        String lowerSource = source == null ? "" : source.toLowerCase();
        String lower = text.toLowerCase();
        for (String word : INVENTED) {
            if (lower.contains(word) && !lowerSource.contains(word)) return false;
        }

        Matcher c = CITATION.matcher(text);
        while (c.find()) {
            int k = Integer.parseInt(c.group(1));
            if (k < 1 || k > citable) return false;        // a citation of a report that does not exist
        }

        Set<String> allowed = new HashSet<>();
        Matcher s = NUMBER.matcher(source == null ? "" : source);
        while (s.find()) allowed.add(plain(s.group()));

        Matcher n = NUMBER.matcher(CITATION.matcher(text).replaceAll(" "));
        while (n.find()) {
            if (!allowed.contains(plain(n.group()))) return false;   // a number that is in none of the reports
        }
        return true;
    }

    private static String plain(String digits) {
        String t = digits.replaceFirst("^0+(?=\\d)", "");
        return t.isEmpty() ? "0" : t;
    }
}