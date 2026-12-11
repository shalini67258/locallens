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

// The summary for ONE area (the user's registered city, state or all of India).
// Every number is counted from real reports. The AI only writes the 2 to 3 sentence narrative from those reports.
@Service
public class SummaryService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostService postService;

    @Autowired
    private AiService aiService;

    // look at the last 7 days; if there is nothing, widen to 30 days
    private static final int[] WINDOWS_DAYS = {7, 30};
    private static final long CACHE_MS = 10 * 60 * 1000L;   // reuse a narrative for 10 minutes
    private static final int MAX_LOCALITIES = 6;
    private static final int MAX_HIGHLIGHTS = 4;

    private record Cached(String narrative, int incidents, LocalDateTime newest, long savedAt) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    // area = "" / "all" / "all india"  ->  whole country;  anything else = place text, e.g. "Hyderabad" or "Telangana"
    public Map<String, Object> summarize(String areaParam) {
        String raw = areaParam == null ? "" : areaParam.trim();
        boolean all = isAll(raw);
        String key = all ? "all" : raw.toLowerCase();
        String label = all ? "All India" : raw;

        // ---------- real reports in the area, newest first ----------
        List<Post> everything = postRepository.findAllByOrderByCreatedAtDesc();
        List<Post> posts = new ArrayList<>();
        int days = WINDOWS_DAYS[WINDOWS_DAYS.length - 1];

        for (int d : WINDOWS_DAYS) {
            LocalDateTime since = LocalDateTime.now().minusDays(d);
            List<Post> found = new ArrayList<>();
            for (Post p : everything) {
                if (p.getCreatedAt() == null || !p.getCreatedAt().isAfter(since)) continue;
                if (!all && (p.getArea() == null || !p.getArea().toLowerCase().contains(key))) continue;
                found.add(p);
            }
            if (!found.isEmpty()) {
                posts = found;
                days = d;
                break;
            }
        }

        // nothing to summarise: a fixed message, no AI call, nothing invented
        if (posts.isEmpty()) {
            return emptyReply(label, days);
        }

        // ---------- one incident = one entry, however many people reported it ----------
        List<Map<String, Object>> incidents = postService.mergeSimilarPosts(posts);

        Map<String, Integer> categoryCount = new LinkedHashMap<>();
        Map<String, String> categoryEmoji = new HashMap<>();
        Map<String, Integer> localityCount = new LinkedHashMap<>();
        Map<String, Set<String>> localityCategories = new HashMap<>();
        Map<String, Integer> localityHigh = new HashMap<>();
        int emergencies = 0;
        int verified = 0;
        int high = 0;

        for (Map<String, Object> inc : incidents) {
            String category = str(inc.get("category"));
            categoryCount.merge(category, 1, Integer::sum);
            categoryEmoji.putIfAbsent(category, str(inc.get("emoji")));

            String locality = locality(str(inc.get("area")));
            localityCount.merge(locality, 1, Integer::sum);
            localityCategories.computeIfAbsent(locality, k -> new LinkedHashSet<>()).add(category);

            if ("High".equals(inc.get("severity"))) {
                high++;
                localityHigh.merge(locality, 1, Integer::sum);
            }
            if ("Emergency".equals(category)) emergencies++;

            String verdict = str(inc.get("verdict"));
            if ("Likely Happening".equals(verdict) || "Very Likely Happening".equals(verdict)) verified++;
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
        localityCount.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .limit(MAX_LOCALITIES)
            .forEach(e -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", e.getKey());
                m.put("count", e.getValue());
                m.put("categories", new ArrayList<>(localityCategories.get(e.getKey())));
                m.put("high", localityHigh.getOrDefault(e.getKey(), 0));
                localities.add(m);
            });

        // most important first: high priority, then most trusted, then newest
        List<Map<String, Object>> sorted = new ArrayList<>(incidents);
        sorted.sort(Comparator
            .comparingInt((Map<String, Object> m) -> "High".equals(m.get("severity")) ? 0 : 1)
            .thenComparing((Map<String, Object> m) -> -num(m.get("trustScore")))
            .thenComparing((Map<String, Object> m) -> createdAt(m),
                Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())));

        List<Map<String, Object>> highlights = new ArrayList<>();
        for (Map<String, Object> inc : sorted) {
            if (highlights.size() >= MAX_HIGHLIGHTS) break;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("category", inc.get("category"));
            m.put("emoji", inc.get("emoji"));
            m.put("locality", locality(str(inc.get("area"))));
            m.put("content", inc.get("content"));
            m.put("severity", inc.get("severity"));
            m.put("verdict", inc.get("verdict"));
            m.put("trustScore", inc.get("trustScore"));
            m.put("reportCount", inc.get("reportCount"));
            m.put("createdAt", inc.get("createdAt"));
            highlights.add(m);
        }

        // ---------- the narrative: AI from the real reports, else plain facts ----------
        LocalDateTime newest = posts.get(0).getCreatedAt();
        String narrative;
        boolean usedAi;
        boolean fromCache = false;

        Cached hit = cache.get(key);
        if (hit != null
                && hit.incidents() == incidents.size()
                && hit.newest() != null && hit.newest().equals(newest)
                && System.currentTimeMillis() - hit.savedAt() < CACHE_MS) {
            narrative = hit.narrative();
            usedAi = true;
            fromCache = true;
        } else {
            String ai = aiService.summarizeArea(representativePosts(posts, incidents), label, incidents.size());
            if (ai != null) {
                cache.put(key, new Cached(ai, incidents.size(), newest, System.currentTimeMillis()));
                narrative = ai;
                usedAi = true;
            } else {
                narrative = factsSentence(label, days, incidents.size(), posts.size(), categories, localities, high);
                usedAi = false;
            }
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("area", label);
        r.put("summary", narrative);
        r.put("count", incidents.size());        // distinct incidents
        r.put("reports", posts.size());          // individual reports
        r.put("window", "last " + days + " days");
        r.put("emergencies", emergencies);
        r.put("verified", verified);
        r.put("highPriority", high);
        r.put("categories", categories);
        r.put("localities", localities);
        r.put("highlights", highlights);
        r.put("usedAi", usedAi);
        r.put("cached", fromCache);
        return r;
    }

    public static boolean isAll(String a) {
        return a == null || a.isBlank()
            || a.equalsIgnoreCase("all")
            || a.equalsIgnoreCase("all india")
            || a.equalsIgnoreCase("india");
    }

    // ---------------- helpers ----------------

    private Map<String, Object> emptyReply(String label, int days) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("area", label);
        r.put("summary", "No reports in " + label + " in the last " + days + " days yet. Be the first to post an update!");
        r.put("count", 0);
        r.put("reports", 0);
        r.put("window", "last " + days + " days");
        r.put("emergencies", 0);
        r.put("verified", 0);
        r.put("highPriority", 0);
        r.put("categories", new ArrayList<>());
        r.put("localities", new ArrayList<>());
        r.put("highlights", new ArrayList<>());
        r.put("usedAi", false);
        r.put("cached", false);
        return r;
    }

    // the first report of every incident, so the AI never reads the same thing twice
    private List<Post> representativePosts(List<Post> posts, List<Map<String, Object>> incidents) {
        Map<Long, Post> byId = new HashMap<>();
        for (Post p : posts) byId.put(p.getId(), p);

        List<Post> list = new ArrayList<>();
        for (Map<String, Object> inc : incidents) {
            if (inc.get("id") instanceof Long id && byId.containsKey(id)) list.add(byId.get(id));
        }
        return list.isEmpty() ? posts : list;
    }

    // used only when the AI is unreachable: plain facts counted from the real reports
    private String factsSentence(String label, int days, int incidents, int reports,
                                 List<Map<String, Object>> categories, List<Map<String, Object>> localities, int high) {
        StringBuilder top = new StringBuilder();
        for (int i = 0; i < Math.min(3, categories.size()); i++) {
            if (i > 0) top.append(", ");
            top.append(categories.get(i).get("count")).append(" ").append(categories.get(i).get("category"));
        }

        StringBuilder s = new StringBuilder();
        s.append(label).append(" has ").append(incidents).append(incidents == 1 ? " incident" : " incidents")
            .append(" in the last ").append(days).append(" days (from ").append(reports)
            .append(reports == 1 ? " report" : " reports").append("): ").append(top).append(".");
        if (!localities.isEmpty()) {
            s.append(" Most reports come from ").append(localities.get(0).get("name")).append(".");
        }
        if (high > 0) {
            s.append(" ").append(high).append(high == 1 ? " is" : " are").append(" rated high priority.");
        }
        return s.toString();
    }

    private static String locality(String area) {
        if (area == null || area.isBlank()) return "Unknown";
        return area.split(",")[0].trim();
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