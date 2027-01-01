package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.service.PlaceMatcher.Query;
import com.locallens.backend.service.PlaceMatcher.Where;

// A summary for ONE place (area, locality, city, district, state, all of India) or for a circle around a position.
// The order is always the same: 1) choose only the reports that belong to the place, 2) count and group them,
// 3) let the AI word it (only when there are enough reports), 4) check the wording against the reports.
@Service
public class SummaryService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostService postService;

    @Autowired
    private AiService aiService;

    private static final int[] WINDOWS_DAYS = {7, 30, 90, 365};   // the newest period that has any report is used
    private static final long CACHE_MS = 30 * 60 * 1000L;         // an AI wording is reused for 30 minutes, by everyone
    private static final int MIN_FOR_AI = 3;                      // fewer incidents than this: no AI, plain summary
    private static final int PROMPT_ITEMS = 8;
    private static final int PER_SECTION = 5;
    private static final int MAX_SOURCES = 12;
    private static final int MAX_GROUPS = 6;

    private record Cached(String narrative, long savedAt) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    // free text such as a saved home city ("Hyderabad"), or all of India
    public Map<String, Object> summarize(String areaParam) {
        String raw = areaParam == null ? "" : areaParam.trim();
        if (isAll(raw)) return build(new Query("all", "", "", "", "", null, null, 0), "All India");
        return build(new Query("any", raw, "", "", "", null, null, 0), raw);
    }

    // one exact level: "area", "locality", "city", "district" or "state"
    public Map<String, Object> summarizePlace(Query q) {
        boolean hasState = q.state() != null && !q.state().isBlank();
        String label = switch (q.level()) {
            case "area", "locality" -> q.name() + (q.city() == null || q.city().isBlank() ? "" : ", " + q.city());
            case "city", "district" -> q.name() + (hasState ? ", " + q.state() : "");
            default -> q.name();
        };
        return build(q, label);
    }

    // reports inside a circle around a position. The position is rounded to about 1 km and is used only for this
    // one calculation: it is never stored and never returned.
    public Map<String, Object> summarizeNear(double lat, double lng, int radiusKm, String placeLabel, String city) {
        double clat = GeoUtil.round(lat, 2);
        double clng = GeoUtil.round(lng, 2);
        String where = placeLabel == null || placeLabel.isBlank() ? "you" : placeLabel;
        String label = "within " + radiusKm + " km of " + where;

        Map<String, Object> result = build(new Query("nearby", "", "", "", "", clat, clng, radiusKm), label);

        // reports in this city that are still waiting to be placed on the map
        long pending = 0;
        String cityKey = city == null ? "" : city.trim().toLowerCase();
        if (!cityKey.isEmpty()) {
            LocalDateTime since = LocalDateTime.now().minusDays(30);
            for (Post p : postRepository.findAllByOrderByCreatedAtDesc()) {
                if (p.getLatitude() == null && p.getCreatedAt() != null && p.getCreatedAt().isAfter(since)
                        && p.getArea() != null && p.getArea().toLowerCase().contains(cityKey)) {
                    pending++;
                }
            }
        }
        result.put("radiusKm", radiusKm);
        result.put("pendingLocation", pending);
        return result;
    }

    public static boolean isAll(String a) {
        return a == null || a.isBlank()
            || a.equalsIgnoreCase("all")
            || a.equalsIgnoreCase("all india")
            || a.equalsIgnoreCase("india");
    }

    // ---------------------------------------------------------------- the engine

    @SuppressWarnings("unchecked")
    private Map<String, Object> build(Query query, String label0) {
        List<Post> everything = postRepository.findAllByOrderByCreatedAtDesc();
        List<Where> wheres = new ArrayList<>();
        for (Post p : everything) wheres.add(new Where(p.getArea(), p.getLatitude(), p.getLongitude()));

        // a city's centre is learned from reports that name it (so places without the city in their text are still included)
        Query q = query;
        if (q.lat() == null && ("city".equals(q.level()) || "any".equals(q.level())) && !PlaceMatcher.isStateName(q.name())) {
            double[] center = PlaceMatcher.deriveCenter(wheres, q.name());
            if (center != null) q = q.withCenter(center[0], center[1]);
        }
        String matchedBy = PlaceMatcher.describe(q);

        // 1) ONLY the reports that belong to this place
        List<Post> posts = new ArrayList<>();
        int days = WINDOWS_DAYS[WINDOWS_DAYS.length - 1];
        for (int d : WINDOWS_DAYS) {
            LocalDateTime since = LocalDateTime.now().minusDays(d);
            List<Post> found = new ArrayList<>();
            for (int i = 0; i < everything.size(); i++) {
                Post p = everything.get(i);
                if (p.getCreatedAt() == null || !p.getCreatedAt().isAfter(since)) continue;
                if (PlaceMatcher.matches(q, wheres.get(i))) found.add(p);
            }
            if (!found.isEmpty()) {
                posts = found;
                days = d;
                break;
            }
        }
        if (posts.isEmpty()) return emptyReply(label0, matchedBy);

        String label = label0;
        boolean wholeCountry = "all".equals(q.level());
        if (("any".equals(q.level()) || "city".equals(q.level())) && (q.state() == null || q.state().isBlank())
                && !PlaceMatcher.isStateName(q.name())) {
            String state = mostCommonState(posts);
            if (!state.isEmpty() && !label.toLowerCase().contains(state.toLowerCase())) label = label + ", " + state;
        }

        // 2) one incident = one entry, however many people reported it; most important first
        List<Map<String, Object>> incidents = postService.mergeSimilarPosts(posts);
        incidents.sort(Comparator
            .comparingInt((Map<String, Object> m) -> "High".equals(m.get("severity")) ? 0 : 1)
            .thenComparing((Map<String, Object> m) -> -num(m.get("trustScore")))
            .thenComparing((Map<String, Object> m) -> createdAt(m),
                Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));

        Map<String, List<Map<String, Object>>> bySection = new LinkedHashMap<>();
        for (SummarySections.Section s : SummarySections.ORDER) bySection.put(s.key(), new ArrayList<>());

        Map<String, Integer> categoryCount = new LinkedHashMap<>();
        Map<String, String> categoryEmoji = new HashMap<>();
        Map<String, Integer> groupCount = new LinkedHashMap<>();
        Map<String, Set<String>> groupCategories = new HashMap<>();
        Map<String, Integer> groupHigh = new HashMap<>();
        int emergencies = 0;
        int verified = 0;
        int high = 0;

        for (Map<String, Object> inc : incidents) {
            String category = str(inc.get("category"));
            bySection.get(SummarySections.sectionOf(category)).add(inc);
            categoryCount.merge(category, 1, Integer::sum);
            categoryEmoji.putIfAbsent(category, str(inc.get("emoji")));

            String group = wholeCountry ? nonEmpty(stateOf(str(inc.get("area"))), "Unknown") : locality(str(inc.get("area")));
            groupCount.merge(group, 1, Integer::sum);
            groupCategories.computeIfAbsent(group, k -> new LinkedHashSet<>()).add(category);
            if ("High".equals(inc.get("severity"))) {
                high++;
                groupHigh.merge(group, 1, Integer::sum);
            }
            if ("Emergency".equals(category)) emergencies++;
            String verdict = str(inc.get("verdict"));
            if ("Likely Happening".equals(verdict) || "Very Likely Happening".equals(verdict)) verified++;
        }

        List<Map<String, Object>> sections = new ArrayList<>();
        List<Map<String, Object>> sources = new ArrayList<>();      // numbered: these are the [1], [2] the wording cites
        for (SummarySections.Section s : SummarySections.ORDER) {
            List<Map<String, Object>> list = bySection.get(s.key());
            if (list.isEmpty()) continue;
            List<Map<String, Object>> items = new ArrayList<>();
            for (Map<String, Object> inc : list) {
                if (items.size() >= PER_SECTION || sources.size() >= MAX_SOURCES) break;
                Map<String, Object> item = item(inc, sources.size() + 1);
                items.add(item);
                sources.add(item);
            }
            Map<String, Object> sec = new LinkedHashMap<>();
            sec.put("key", s.key());
            sec.put("title", s.title());
            sec.put("count", list.size());
            sec.put("items", items);
            sections.add(sec);
        }

        List<Map<String, Object>> categories = new ArrayList<>();
        categoryCount.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .forEach(e -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("category", e.getKey());
                m.put("emoji", categoryEmoji.get(e.getKey()));
                m.put("count", e.getValue());
                categories.add(m);
            });

        List<Map<String, Object>> localities = new ArrayList<>();
        groupCount.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .limit(MAX_GROUPS)
            .forEach(e -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", e.getKey());
                m.put("count", e.getValue());
                m.put("categories", new ArrayList<>(groupCategories.get(e.getKey())));
                m.put("high", groupHigh.getOrDefault(e.getKey(), 0));
                localities.add(m);
            });

        List<Map<String, Object>> highlights = new ArrayList<>();
        for (Map<String, Object> inc : incidents) {
            if (highlights.size() >= 4) break;
            highlights.add(item(inc, 0));
        }

        // 3) the wording: AI only when there are enough reports, and only if it passes the check
        String plain = plainSummary(label, incidents.size(), posts.size(), sections);
        String narrative = plain;
        boolean usedAi = false;
        boolean aiRejected = false;
        boolean fromCache = false;

        if (incidents.size() >= MIN_FOR_AI) {
            String block = promptBlock(label, days, incidents.size(), sources);
            int citable = Math.min(sources.size(), PROMPT_ITEMS);
            String cacheKey = label + "|" + q.level() + "|" + fingerprint(sources, incidents.size());

            Cached hit = cache.get(cacheKey);
            if (hit != null && System.currentTimeMillis() - hit.savedAt() < CACHE_MS) {
                narrative = hit.narrative();
                usedAi = true;
                fromCache = true;
            } else {
                String ai = aiService.summarizeIncidents(label, block);
                if (ai != null && NarrativeGuard.acceptable(ai, block, citable)) {
                    if (cache.size() > 500) cache.clear();
                    narrative = ai.trim();
                    cache.put(cacheKey, new Cached(narrative, System.currentTimeMillis()));
                    usedAi = true;
                } else {
                    aiRejected = ai != null;    // wording did not match the reports: the plain summary is used
                }
            }
        }

        // 4) be honest about how much there is to go on
        List<String> notes = new ArrayList<>();
        String confidence = incidents.size() >= MIN_FOR_AI ? "good" : "limited";
        if (incidents.size() < MIN_FOR_AI) {
            notes.add("Only " + incidents.size() + (incidents.size() == 1 ? " incident was" : " incidents were")
                + " found here, so this summary may be incomplete.");
        }
        if (days > 7) {
            notes.add("Nothing was reported in the last 7 days, so reports from the last " + (days == 365 ? "year" : days + " days") + " are shown.");
        }
        if (aiRejected) {
            notes.add("The AI wording did not match the reports, so the summary below was built directly from them.");
        }

        List<Map<String, Object>> sourcesOut = new ArrayList<>();
        for (Map<String, Object> s : sources) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("n", s.get("n"));
            m.put("id", s.get("id"));
            m.put("title", shorten(str(s.get("content")), 90));
            m.put("category", s.get("category"));
            m.put("locality", s.get("locality"));
            m.put("link", s.get("link"));
            sourcesOut.add(m);
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("area", label);
        r.put("summary", narrative);
        r.put("count", incidents.size());                 // distinct incidents
        r.put("reports", posts.size());                   // individual reports
        r.put("window", "last " + (days == 365 ? "year" : days + " days"));
        r.put("newestAt", posts.get(0).getCreatedAt());
        r.put("matchedBy", matchedBy);
        r.put("confidence", confidence);
        r.put("note", String.join(" ", notes));
        r.put("emergencies", emergencies);
        r.put("verified", verified);
        r.put("highPriority", high);
        r.put("categories", categories);
        r.put("localities", localities);
        r.put("sections", sections);
        r.put("sources", sourcesOut);
        r.put("highlights", highlights);
        r.put("usedAi", usedAi);
        r.put("cached", fromCache);
        return r;
    }

    private Map<String, Object> emptyReply(String label, String matchedBy) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("area", label);
        r.put("summary", "No reports were found for " + label + ". Nothing is shown because nothing has been reported, and nothing has been guessed.");
        r.put("count", 0);
        r.put("reports", 0);
        r.put("window", "no reports");
        r.put("newestAt", null);
        r.put("matchedBy", matchedBy);
        r.put("confidence", "none");
        r.put("note", "Be the first to post an update for this place.");
        r.put("emergencies", 0);
        r.put("verified", 0);
        r.put("highPriority", 0);
        r.put("categories", new ArrayList<>());
        r.put("localities", new ArrayList<>());
        r.put("sections", new ArrayList<>());
        r.put("sources", new ArrayList<>());
        r.put("highlights", new ArrayList<>());
        r.put("usedAi", false);
        r.put("cached", false);
        return r;
    }

    private Map<String, Object> item(Map<String, Object> inc, int n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("n", n);
        m.put("id", inc.get("id"));
        m.put("category", inc.get("category"));
        m.put("emoji", inc.get("emoji"));
        m.put("locality", locality(str(inc.get("area"))));
        m.put("content", inc.get("content"));
        m.put("severity", inc.get("severity"));
        m.put("verdict", inc.get("verdict"));
        m.put("trustScore", inc.get("trustScore"));
        m.put("reportCount", inc.get("reportCount"));
        m.put("createdAt", inc.get("createdAt"));
        m.put("link", "/feed?post=" + inc.get("id"));
        return m;
    }

    // the exact text the AI is given. The same text is used to check what it wrote.
    private String promptBlock(String label, int days, int total, List<Map<String, Object>> sources) {
        StringBuilder b = new StringBuilder();
        b.append("Place: ").append(label).append('\n');
        b.append("Incidents: ").append(total).append('\n');
        b.append("Period: last ").append(days == 365 ? "year" : days + " days").append('\n');
        for (int i = 0; i < Math.min(sources.size(), PROMPT_ITEMS); i++) {
            Map<String, Object> s = sources.get(i);
            int reports = num(s.get("reportCount"));
            b.append(s.get("n")).append(". [").append(s.get("category")).append("] ").append(s.get("locality")).append(": ")
                .append(shorten(str(s.get("content")).replace('\n', ' '), 200))
                .append(" (").append(reports).append(reports == 1 ? " report, " : " reports, ").append(s.get("verdict")).append(")\n");
        }
        return b.toString();
    }

    // used when there is too little to give the AI, or when the AI's wording was refused: built straight from the reports
    @SuppressWarnings("unchecked")
    private String plainSummary(String label, int incidents, int reports, List<Map<String, Object>> sections) {
        StringBuilder s = new StringBuilder();
        s.append(label).append(" has ").append(incidents).append(incidents == 1 ? " incident" : " incidents")
            .append(" (from ").append(reports).append(reports == 1 ? " report" : " reports").append(").");
        for (Map<String, Object> sec : sections) {
            List<Map<String, Object>> items = (List<Map<String, Object>>) sec.get("items");
            s.append(' ').append(sec.get("title")).append(": ");
            int shown = 0;
            for (Map<String, Object> it : items) {
                if (shown >= 2) break;
                if (shown++ > 0) s.append("; ");
                s.append('"').append(shorten(str(it.get("content")).replace('\n', ' '), 70)).append("\" in ")
                    .append(it.get("locality")).append(" [").append(it.get("n")).append(']');
            }
            int more = num(sec.get("count")) - shown;
            if (more > 0) s.append(" and ").append(more).append(" more");
            s.append('.');
        }
        return s.toString();
    }

    private String fingerprint(List<Map<String, Object>> sources, int total) {
        StringBuilder b = new StringBuilder().append(total);
        for (Map<String, Object> s : sources) b.append(',').append(s.get("id")).append(':').append(s.get("reportCount"));
        return Integer.toHexString(b.toString().hashCode());
    }

    // "...Hyderabad, Quthbullapur mandal, Medchal-Malkajgiri, Telangana, 500055, India" -> "Telangana"
    static String stateOf(String area) {
        List<String> parts = PlaceMatcher.tokens(area);
        return parts.isEmpty() ? "" : parts.get(parts.size() - 1);
    }

    private static String mostCommonState(List<Post> posts) {
        Map<String, Integer> count = new HashMap<>();
        for (Post p : posts) {
            String s = stateOf(p.getArea());
            if (!s.isEmpty() && PlaceMatcher.isStateName(s)) count.merge(s, 1, Integer::sum);
        }
        String best = "";
        int max = 0;
        for (Map.Entry<String, Integer> e : count.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    private static String nonEmpty(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String locality(String area) {
        if (area == null || area.isBlank()) return "Unknown";
        return area.split(",")[0].trim();
    }

    private static String shorten(String text, int max) {
        String t = text == null ? "" : text.trim();
        return t.length() <= max ? t : t.substring(0, max - 3).trim() + "...";
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private static int num(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    private static LocalDateTime createdAt(Map<String, Object> m) {
        return m.get("createdAt") instanceof LocalDateTime t ? t : null;
    }
}