package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;

@Service
public class SummaryService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private AiService aiService;

    private static final int DAYS = 7;
    private static final long CACHE_MS = 10 * 60 * 1000L;   // reuse a summary for 10 minutes

    private record Cached(String summary, int count, LocalDateTime newest, long savedAt) {}

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    // area = "" / "all" / "all india"  -> whole country;  anything else = place text, e.g. "Nalgonda"
    public Map<String, Object> summarize(String areaParam) {
        String raw = areaParam == null ? "" : areaParam.trim();
        boolean all = isAll(raw);
        String key = all ? "all" : raw.toLowerCase();
        String label = all ? "All India" : raw;

        LocalDateTime since = LocalDateTime.now().minusDays(DAYS);

        // real reports from the last 7 days whose address contains the place text
        List<Post> posts = postRepository.findAllByOrderByCreatedAtDesc().stream()
            .filter(p -> p.getCreatedAt() != null && p.getCreatedAt().isAfter(since))
            .filter(p -> all || (p.getArea() != null && p.getArea().toLowerCase().contains(key)))
            .toList();

        // nothing to summarise: a fixed message, no AI call, nothing invented
        if (posts.isEmpty()) {
            return reply(label, "No reports in " + label + " in the last " + DAYS
                + " days yet. Be the first to post an update!", 0, false, false);
        }

        // same data as last time and still fresh -> reuse
        LocalDateTime newest = posts.get(0).getCreatedAt();
        Cached hit = cache.get(key);
        if (hit != null
                && hit.count() == posts.size()
                && hit.newest().equals(newest)
                && System.currentTimeMillis() - hit.savedAt() < CACHE_MS) {
            return reply(label, hit.summary(), posts.size(), true, true);
        }

        String ai = aiService.summarizeArea(posts, label, posts.size());
        if (ai != null) {
            cache.put(key, new Cached(ai, posts.size(), newest, System.currentTimeMillis()));
            return reply(label, ai, posts.size(), true, false);
        }

        // AI unreachable: show plain facts counted from the real reports
        return reply(label, factsSummary(label, posts), posts.size(), false, false);
    }

    public static boolean isAll(String a) {
        return a == null || a.isBlank()
            || a.equalsIgnoreCase("all")
            || a.equalsIgnoreCase("all india")
            || a.equalsIgnoreCase("india");
    }

    private Map<String, Object> reply(String label, String summary, int count, boolean usedAi, boolean cached) {
        Map<String, Object> r = new HashMap<>();
        r.put("area", label);
        r.put("summary", summary);
        r.put("count", count);
        r.put("window", "last " + DAYS + " days");
        r.put("usedAi", usedAi);
        r.put("cached", cached);
        return r;
    }

    private String factsSummary(String label, List<Post> posts) {
        Map<String, Long> byCategory = posts.stream()
            .collect(Collectors.groupingBy(Post::getCategory, Collectors.counting()));

        String top = byCategory.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .limit(3)
            .map(e -> e.getValue() + " " + e.getKey())
            .collect(Collectors.joining(", "));

        long high = posts.stream().filter(p -> "High".equals(p.getSeverity())).count();

        Post latest = posts.get(0);
        String content = latest.getContent();
        if (content.length() > 90) content = content.substring(0, 90) + "...";

        return "The AI summary is unavailable right now, so here are the facts. " + label + " has "
            + posts.size() + " report" + (posts.size() > 1 ? "s" : "") + " in the last " + DAYS
            + " days (" + top + ")"
            + (high > 0 ? ", " + high + " rated high priority" : "")
            + ". Latest: " + latest.getCategory() + " in "
            + latest.getArea().split(",")[0].trim() + " - \"" + content + "\"";
    }
}
