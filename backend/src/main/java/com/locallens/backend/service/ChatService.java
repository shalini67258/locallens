package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;

@Service
public class ChatService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostService postService;

    @Autowired
    private SimilarityService similarityService;

    @Autowired
    private AiService aiService;

    private static final int RECENT_DAYS = 7;   // the bot only knows the last 7 days
    private static final int MAX_POSTS = 100;   // safety cap on how many reports are grouped
    private static final int MAX_CARDS = 8;     // how many incidents are given to the AI

    private static final DateTimeFormatter FMT =
        DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH);

    // Words that say nothing about WHICH place or WHAT incident the user means
    private static final Set<String> GENERIC = new HashSet<>(List.of(
        "the", "and", "for", "are", "was", "were", "what", "whats", "who", "whom", "which", "when",
        "where", "why", "how", "this", "that", "these", "those", "there", "here", "with", "from",
        "about", "tell", "show", "give", "please", "happening", "happen", "happened", "happens",
        "going", "news", "update", "updates", "latest", "recent", "recently", "currently", "today",
        "tonight", "now", "real", "true", "fake", "genuine", "sure", "right", "any", "anything",
        "something", "some", "have", "has", "had", "been", "can", "could", "would", "should", "will",
        "you", "your", "our", "area", "areas", "around", "near", "nearby", "reports", "report",
        "reported", "status", "info", "information", "details", "does", "did", "not", "but", "its",
        "just", "also", "much", "many", "more", "most", "say", "said", "city", "place", "verified",
        "verify", "confirmed", "trust", "trusted", "credible"
    ));

    private record Scored(Map<String, Object> card, int score) {}

    // ============================================================
    // MAIN ENTRY
    // ============================================================
    public Map<String, Object> ask(String question, String previous, String city) {
        List<Map<String, Object>> cards = loadRecentCards();

        // the words that name a place or an incident (greetings and filler removed)
        String basis = question;
        List<String> words = specificWords(question);
        if (words.isEmpty() && previous != null && !previous.isBlank()) {
            // follow-up such as "is it real?" -> reuse the previous question's topic
            List<String> prevWords = specificWords(previous);
            if (!prevWords.isEmpty()) {
                words = prevWords;
                basis = previous;
            }
        }
        boolean generic = words.isEmpty();
        Set<String> topicTokens = new HashSet<>(similarityService.tokenize(basis));

        // score every incident against the question, keep the best ones
        List<Scored> scored = new ArrayList<>();
        for (Map<String, Object> card : cards) {
            int s = score(card, words, topicTokens);
            if (s > 0) scored.add(new Scored(card, s));
        }
        scored.sort((a, b) -> Integer.compare(b.score(), a.score())); // stable: newest first on ties

        List<Map<String, Object>> picked = new ArrayList<>();
        for (Scored s : scored) {
            if (picked.size() >= MAX_CARDS) break;
            picked.add(s.card());
        }

        // a general question ("what's happening?") -> the user's city first, else the latest reports
        if (picked.isEmpty() && generic) {
            List<Map<String, Object>> pool = cards;
            if (city != null && !city.isBlank()) {
                String key = city.trim().toLowerCase();
                List<Map<String, Object>> inCity = new ArrayList<>();
                for (Map<String, Object> c : cards) {
                    if (str(c.get("area")).toLowerCase().contains(key)) inCity.add(c);
                }
                if (!inCity.isEmpty()) pool = inCity;
            }
            for (Map<String, Object> c : pool) {
                if (picked.size() >= MAX_CARDS) break;
                picked.add(c);
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("window", "last " + RECENT_DAYS + " days");

        // nothing to answer from: a fixed reply, no AI call, nothing invented
        if (picked.isEmpty()) {
            response.put("answer", generic
                ? "There are no reports in the last " + RECENT_DAYS + " days yet. Be the first to post one!"
                : "I couldn't find any reports from the last " + RECENT_DAYS
                    + " days that match your question. I only answer from reports people have posted on LocalLens.");
            response.put("sources", new ArrayList<>());
            response.put("usedAi", false);
            return response;
        }

        // build the evidence block for the AI
        StringBuilder data = new StringBuilder();
        Set<String> areas = new LinkedHashSet<>();
        List<Map<String, Object>> sources = new ArrayList<>();
        int i = 1;
        for (Map<String, Object> c : picked) {
            String area = shortArea(c.get("area"));
            areas.add(area);

            String content = str(c.get("content")).replace("\"", "'").replace("\n", " ");
            String date = c.get("createdAt") instanceof LocalDateTime t ? t.format(FMT) : "";

            data.append("#").append(i++)
                .append(" [").append(str(c.get("category"))).append("] ").append(area)
                .append(" | severity: ").append(str(c.get("severity")))
                .append(" | verdict: ").append(str(c.get("verdict")))
                .append(" (").append(str(c.get("trustScore"))).append("%)")
                .append(" | reports: ").append(str(c.get("reportCount")))
                .append(", confirmed: ").append(str(c.get("confirmedCount")))
                .append(", denied: ").append(str(c.get("deniedCount")))
                .append(" | posted: ").append(date)
                .append(" | text: \"").append(content).append("\"\n");

            // the same facts, shown to the user as proof under the answer (no emails)
            Map<String, Object> src = new HashMap<>();
            src.put("id", c.get("id"));
            src.put("emoji", c.get("emoji"));
            src.put("category", c.get("category"));
            src.put("area", area);
            src.put("severity", c.get("severity"));
            src.put("verdict", c.get("verdict"));
            src.put("trustScore", c.get("trustScore"));
            src.put("reportCount", c.get("reportCount"));
            src.put("content", c.get("content"));
            src.put("createdAt", c.get("createdAt"));
            sources.add(src);
        }
        data.insert(0, "Areas covered by this data: " + String.join("; ", areas) + "\n");

        String answer = aiService.chatAnswer(data.toString(), question, previous);

        if (answer == null) {
            response.put("answer",
                "âš ï¸ The AI assistant could not be reached right now, so here are the matching reports "
                + "exactly as stored. Check each verdict before acting.");
            response.put("usedAi", false);
        } else {
            response.put("answer", answer);
            response.put("usedAi", true);
        }
        response.put("sources", sources);
        return response;
    }

    // ============================================================
    // LOAD: recent reports, grouped and scored exactly like the feed
    // ============================================================
    private List<Map<String, Object>> loadRecentCards() {
        LocalDateTime since = LocalDateTime.now().minusDays(RECENT_DAYS);
        List<Post> recent = postRepository.findAllByOrderByCreatedAtDesc().stream()
            .filter(p -> p.getCreatedAt() != null && p.getCreatedAt().isAfter(since))
            .limit(MAX_POSTS)
            .toList();
        return postService.mergeSimilarPosts(recent);
    }

    // ============================================================
    // MATCHING
    // ============================================================
    private List<String> specificWords(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String w : text.toLowerCase().split("[^a-z0-9]+")) {
            if (w.length() >= 3 && !GENERIC.contains(w)) out.add(w);
        }
        return out;
    }

    // place match counts most (3), wording/category/severity match counts 1
    private int score(Map<String, Object> card, List<String> words, Set<String> topicTokens) {
        String area = str(card.get("area")).toLowerCase();
        String body = (str(card.get("category")) + " " + str(card.get("content")) + " "
            + str(card.get("severity")) + " " + str(card.get("verdict"))).toLowerCase();

        int s = 0;
        for (String w : words) {
            if (containsWord(area, w)) s += 3;
            else if (containsWord(body, w)) s += 1;
        }

        if (!topicTokens.isEmpty()) {
            Set<String> cardTokens = new HashSet<>(similarityService.tokenize(
                str(card.get("category")) + " " + str(card.get("content"))));
            for (String t : topicTokens) {
                if (cardTokens.contains(t)) s += 1;
            }
        }
        return s;
    }

    // "emergencies" matches "emergency", "flooding" matches "flood", "accidents" matches "accident"
    private boolean containsWord(String text, String word) {
        if (text.contains(word)) return true;

        List<String> variants = new ArrayList<>();
        if (word.endsWith("ies") && word.length() > 4) variants.add(word.substring(0, word.length() - 3) + "y");
        if (word.endsWith("es") && word.length() > 4) variants.add(word.substring(0, word.length() - 2));
        if (word.endsWith("s") && word.length() > 3) variants.add(word.substring(0, word.length() - 1));
        if (word.endsWith("ing") && word.length() > 5) variants.add(word.substring(0, word.length() - 3));
        if (word.endsWith("ed") && word.length() > 4) variants.add(word.substring(0, word.length() - 2));

        for (String v : variants) {
            if (v.length() >= 4 && text.contains(v)) return true;
        }
        return false;
    }

    // ============================================================
    // HELPERS
    // ============================================================
    private String shortArea(Object area) {
        String[] parts = str(area).split(",");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            if (i > 0) sb.append(", ");
            sb.append(parts[i].trim());
        }
        return sb.toString();
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
