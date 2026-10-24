package com.locallens.backend.service;

<<<<<<< HEAD
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
=======
import java.util.HashMap;
import java.util.List;
import java.util.Map;
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Post;
<<<<<<< HEAD
import com.locallens.backend.repository.CommentRepository;
=======
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
import com.locallens.backend.repository.PostRepository;

@Service
public class PostService {

    @Autowired
    private PostRepository postRepository;
<<<<<<< HEAD

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private AiService aiService;

    @Autowired
    private SimilarityService similarityService;

    // ============================================================
    // BASIC OPERATIONS
    // ============================================================

    public List<Post> getAllPosts() {
        List<Post> posts = postRepository.findAllByOrderByCreatedAtDesc();
        for (Post post : posts) {
            int count = getSimilarReportsCount(post);
            post.setSimilarCount(count > 1 ? count - 1 : 0);
        }
        return posts;
    }
=======
    @Autowired
private AiService aiService;

    public List<Post> getAllPosts() {
    List<Post> posts = postRepository.findAllByOrderByCreatedAtDesc();
    for (Post post : posts) {
        int count = getSimilarReportsCount(post);
        post.setSimilarCount(count > 1 ? count - 1 : 0); // exclude itself
    }
    return posts;
}
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0

    public List<Post> getPostsByArea(String area) {
        return postRepository.findByAreaIgnoreCase(area);
    }

    public Post createPost(Post post) {
<<<<<<< HEAD
        post.setEmoji(getEmoji(post.getCategory()));
        post.setColor(getColor(post.getCategory()));
        post.setCredibility(aiService.checkCredibility(post.getContent(), post.getCategory()));
        post.setSeverity(aiService.getSeverity(post.getContent(), post.getCategory()));
        return postRepository.save(post);
    }

    public Post editPost(Long id, Post updatedPost, String email) {
        Post post = postRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));

        String owner = post.getPostedBy();
        if (!email.equals(owner) && !"anonymous".equals(owner)) {
            throw new RuntimeException("Not authorized to edit this post");
        }

        post.setContent(updatedPost.getContent());
        post.setCategory(updatedPost.getCategory());
        post.setArea(updatedPost.getArea());
        post.setEmoji(getEmoji(updatedPost.getCategory()));
        post.setColor(getColor(updatedPost.getCategory()));
        post.setCredibility(aiService.checkCredibility(updatedPost.getContent(), updatedPost.getCategory()));
        post.setSeverity(aiService.getSeverity(updatedPost.getContent(), updatedPost.getCategory()));

        return postRepository.save(post);
    }

=======
    post.setEmoji(getEmoji(post.getCategory()));
    post.setColor(getColor(post.getCategory()));
    post.setCredibility(aiService.checkCredibility(post.getContent(), post.getCategory()));
    post.setSeverity(aiService.getSeverity(post.getContent(), post.getCategory()));
    return postRepository.save(post);
}
public int getSimilarReportsCount(Post post) {
    java.time.LocalDateTime oneHourAgo = java.time.LocalDateTime.now().minusHours(24);
    String areaKeyword = post.getArea().split(",")[0].trim();
    System.out.println("=== DEBUG START ===");
    System.out.println("Post ID: " + post.getId());
    System.out.println("Full area: [" + post.getArea() + "]");
    System.out.println("Area keyword: [" + areaKeyword + "]");
    System.out.println("Category: [" + post.getCategory() + "]");
    System.out.println("Searching after: " + oneHourAgo);
    System.out.println("Post createdAt: " + post.getCreatedAt());
    List<Post> similar = postRepository.findSimilarPosts(areaKeyword, post.getCategory(), oneHourAgo);
    System.out.println("Found: " + similar.size() + " posts");
    for (Post p : similar) {
        System.out.println("  -> Match: id=" + p.getId() + " area=[" + p.getArea() + "] category=[" + p.getCategory() + "]");
    }
    System.out.println("=== DEBUG END ===");
    return similar.size();
}
public Post editPost(Long id, Post updatedPost, String email) {
    Post post = postRepository.findById(id)
        .orElseThrow(() -> new RuntimeException("Post not found"));

    // Only owner (or anonymous posts) can edit
    if (!post.getPostedBy().equals(email) && !"anonymous".equals(post.getPostedBy())) {
        throw new RuntimeException("Not authorized to edit this post");
    }

    post.setContent(updatedPost.getContent());
    post.setCategory(updatedPost.getCategory());
    post.setArea(updatedPost.getArea());
    post.setEmoji(getEmoji(updatedPost.getCategory()));
    post.setColor(getColor(updatedPost.getCategory()));
    post.setCredibility(aiService.checkCredibility(updatedPost.getContent(), updatedPost.getCategory()));

    return postRepository.save(post);
}
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    public Post upvotePost(Long id) {
        Post post = postRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));
        post.setUpvotes(post.getUpvotes() + 1);
        return postRepository.save(post);
    }

    public void deletePost(Long id) {
        postRepository.deleteById(id);
    }
<<<<<<< HEAD

    // ============================================================
    // DUPLICATE COUNT (used by /api/posts)
    // ============================================================

    public int getSimilarReportsCount(Post post) {
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        String areaKeyword = post.getArea().split(",")[0].trim();
        return postRepository.findSimilarPosts(areaKeyword, post.getCategory(), since).size();
    }

    // ============================================================
    // GROUPING: which reports describe the SAME incident?  (TF-IDF)
    // ============================================================

    private List<Post> findGroup(Post seed) {
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        String areaKeyword = seed.getArea().split(",")[0].trim();

        // same area + same category + last 24 hours
        List<Post> candidates = postRepository.findSimilarPosts(areaKeyword, seed.getCategory(), since);

        List<Post> group = new ArrayList<>(similarityService.findSimilar(seed, candidates));
        group.sort(Comparator.comparing(Post::getCreatedAt)); // oldest first
        return group;
    }

    // Everyone who reported this incident (used to stop reporters from verifying their own report)
    public Set<String> getGroupReporters(Post post) {
        return findGroup(post).stream()
            .map(Post::getPostedBy)
            .collect(Collectors.toSet());
    }

    // ============================================================
    // MERGED FEED  (each card carries its evidence + trust verdict)
    // ============================================================

    public List<Map<String, Object>> mergeSimilarPosts(List<Post> posts) {
        List<Map<String, Object>> result = new ArrayList<>();
        Set<Long> processed = new HashSet<>();

        for (Post post : posts) {
            if (processed.contains(post.getId())) continue;

            List<Post> sameGroup = findGroup(post).stream()
                .filter(p -> p.getId().equals(post.getId()) || !processed.contains(p.getId()))
                .toList();

            Post original = sameGroup.get(0); // earliest report

            List<String> reporters = sameGroup.stream().map(Post::getPostedBy).distinct().toList();
            int totalUpvotes = sameGroup.stream().mapToInt(Post::getUpvotes).sum();
            int totalConfirmed = sameGroup.stream().mapToInt(Post::getConfirmedCount).sum();
            int totalDenied = sameGroup.stream().mapToInt(Post::getDeniedCount).sum();

            // other ways people worded the SAME incident
            List<String> variants = sameGroup.stream()
                .map(Post::getContent)
                .filter(c -> !c.equalsIgnoreCase(original.getContent()))
                .distinct()
                .toList();

            long supports = 0;
            long disputes = 0;
            for (Post p : sameGroup) {
                supports += commentRepository.countByPostIdAndAiVerdict(p.getId(), "Supports");
                disputes += commentRepository.countByPostIdAndAiVerdict(p.getId(), "Disputes");
            }

            // best photo in the group
            Post imagePost = sameGroup.stream()
                .filter(p -> p.getImageUrl() != null)
                .max(Comparator.comparingInt(PostService::imageRank))
                .orElse(null);

            Map<String, Object> trust = calculateTrust(
                original.getCredibility(), totalConfirmed, totalDenied,
                supports, disputes, reporters.size()
            );

            Map<String, Object> entry = new HashMap<>();
            entry.put("id", original.getId());
            entry.put("area", original.getArea());
            entry.put("category", original.getCategory());
            entry.put("content", original.getContent());
            entry.put("emoji", original.getEmoji());
            entry.put("color", original.getColor());
            entry.put("credibility", original.getCredibility());
            entry.put("severity", original.getSeverity());
            entry.put("createdAt", original.getCreatedAt());
            entry.put("reportedBy", reporters);
            entry.put("reportCount", sameGroup.size());
            entry.put("variants", variants);
            entry.put("upvotes", totalUpvotes);
            entry.put("confirmedCount", totalConfirmed);
            entry.put("deniedCount", totalDenied);
            entry.put("commentSupports", supports);
            entry.put("commentDisputes", disputes);
            entry.put("trustScore", trust.get("score"));
            entry.put("verdict", trust.get("verdict"));
            entry.put("trustBreakdown", trust.get("breakdown"));
            entry.put("allIds", sameGroup.stream().map(Post::getId).toList());

            if (imagePost != null) {
                entry.put("imageUrl", imagePost.getImageUrl());
                entry.put("imageSource", imagePost.getImageSource());
                entry.put("imageClarity", imagePost.getImageClarity());
                entry.put("imageSharpness", imagePost.getImageSharpness());
                entry.put("imageVerdict", imagePost.getImageVerdict());
                entry.put("imageNotes", imagePost.getImageNotes());
            }

            result.add(entry);
            for (Post p : sameGroup) processed.add(p.getId());
        }

        return result;
    }

    private static int imageRank(Post p) {
        String v = p.getImageVerdict();
        if ("Verified".equals(v)) return 3;
        if ("Likely Real".equals(v)) return 2;
        if ("Unverified".equals(v)) return 1;
        return 0; // Warning or never checked
    }

    // ============================================================
    // TRUST VERDICT  -  every point comes from a real count
    //   AI 25  +  independent reporters 25  +  votes 35  +  comments 15
    // ============================================================

    public Map<String, Object> calculateTrust(String credibility,
                                              int confirmed, int denied,
                                              long supports, long disputes,
                                              int reporters) {

        double ai;
        String c = credibility == null ? "" : credibility;
        if (c.equals("Likely Real")) ai = 25;
        else if (c.equals("Less Likely")) ai = 6;
        else if (c.equals("Suspicious")) ai = 0;
        else ai = 12;

        double reporterPts = 25.0 * (Math.min(Math.max(reporters, 1), 5) - 1) / 4.0;

        int votes = confirmed + denied;
        double votePts = votes == 0 ? 0 : 35.0 * confirmed / votes * Math.min(votes, 5) / 5.0;

        long opinions = supports + disputes;
        double commentPts = opinions == 0 ? 0 : 15.0 * supports / opinions * Math.min(opinions, 3) / 3.0;

        int score = (int) Math.round(ai + reporterPts + votePts + commentPts);

        boolean hasEvidence = reporters > 1 || votes > 0 || opinions > 0;
        long support = confirmed + supports;
        long oppose = denied + disputes;

        String verdict;
        if (!hasEvidence) verdict = "Awaiting Verification";
        else if (score >= 75) verdict = "Very Likely Happening";
        else if (score >= 50) verdict = "Likely Happening";
        else if (oppose >= 2 && oppose > support) verdict = "Likely False";
        else verdict = "Unconfirmed";

        Map<String, Object> breakdown = new HashMap<>();
        breakdown.put("ai", Math.round(ai));
        breakdown.put("reporters", Math.round(reporterPts));
        breakdown.put("votes", Math.round(votePts));
        breakdown.put("comments", Math.round(commentPts));

        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("verdict", verdict);
        result.put("breakdown", breakdown);
        return result;
    }

    // ============================================================
    // STATS
    // ============================================================

=======
    // Merge posts that are duplicates of each other into grouped entries
public List<Map<String, Object>> mergeSimilarPosts(List<Post> posts) {
    List<Map<String, Object>> result = new java.util.ArrayList<>();
    java.util.Set<Long> processed = new java.util.HashSet<>();

    for (Post post : posts) {
        if (processed.contains(post.getId())) continue;

        String areaKeyword = post.getArea().split(",")[0].trim();
        java.time.LocalDateTime oneDayAgo = java.time.LocalDateTime.now().minusHours(24);
        List<Post> group = postRepository.findSimilarPosts(areaKeyword, post.getCategory(), oneDayAgo);

        // Also filter by similar content (same suggestion text) for tighter grouping
        List<Post> sameGroup = group.stream()
            .filter(p -> p.getContent().equalsIgnoreCase(post.getContent()))
            .sorted((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt())) // oldest first
            .toList();

        if (sameGroup.isEmpty()) sameGroup = List.of(post);

        Post original = sameGroup.get(0); // earliest report

        List<String> reporters = sameGroup.stream().map(Post::getPostedBy).distinct().toList();
        int totalUpvotes = sameGroup.stream().mapToInt(Post::getUpvotes).sum();
        int totalConfirmed = sameGroup.stream().mapToInt(Post::getConfirmedCount).sum();
        int totalDenied = sameGroup.stream().mapToInt(Post::getDeniedCount).sum();

        Map<String, Object> entry = new HashMap<>();
        entry.put("id", original.getId());
        entry.put("area", original.getArea());
        entry.put("category", original.getCategory());
        entry.put("content", original.getContent());
        entry.put("emoji", original.getEmoji());
        entry.put("color", original.getColor());
        entry.put("credibility", original.getCredibility());
        entry.put("severity", original.getSeverity());
        entry.put("imageUrl", original.getImageUrl());
        entry.put("createdAt", original.getCreatedAt());
        entry.put("reportedBy", reporters);
        entry.put("reportCount", sameGroup.size());
        entry.put("upvotes", totalUpvotes);
        entry.put("confirmedCount", totalConfirmed);
        entry.put("deniedCount", totalDenied);
        entry.put("allIds", sameGroup.stream().map(Post::getId).toList());

        result.add(entry);

        for (Post p : sameGroup) processed.add(p.getId());
    }

    return result;
}

    // REAL STATS from database
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    public Long getTotalPosts() {
        return postRepository.count();
    }

    public Long getEmergencyCount() {
        return postRepository.countByCategory("Emergency");
    }

    public Long getUniqueAreasCount() {
        return postRepository.countDistinctAreas();
    }

<<<<<<< HEAD
    // ============================================================
    // REPORTER REPUTATION
    // ============================================================

    public Map<String, Object> getTrustScore(String email) {
        List<Post> userPosts = postRepository.findByPostedBy(email);

        int totalPosts = userPosts.size();
        int totalUpvotes = userPosts.stream().mapToInt(Post::getUpvotes).sum();
        int score = Math.min(100, (totalPosts * 5) + (totalUpvotes * 2));

        String badge;
        if (score >= 80) badge = "🏆 Trusted Reporter";
        else if (score >= 50) badge = "⭐ Active Contributor";
        else if (score >= 20) badge = "🌱 Growing Member";
        else badge = "🆕 New Member";

        Map<String, Object> result = new HashMap<>();
        result.put("score", score);
        result.put("badge", badge);
        result.put("totalPosts", totalPosts);
        result.put("totalUpvotes", totalUpvotes);
        return result;
    }

    // ============================================================
    // HELPERS
    // ============================================================

=======
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    private String getEmoji(String category) {
        return switch (category) {
            case "Emergency" -> "🚨";
            case "Traffic" -> "🚧";
            case "Water" -> "💧";
            case "Event" -> "🎉";
            case "Power Cut" -> "⚡";
            case "Road Issue" -> "🏗️";
            case "Flood" -> "🌊";
<<<<<<< HEAD
            case "Theft" -> "🚔";
            case "Health" -> "🏥";
=======
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
            default -> "ℹ️";
        };
    }

    private String getColor(String category) {
        return switch (category) {
            case "Emergency", "Flood" -> "red";
            case "Traffic", "Road Issue" -> "yellow";
            case "Event" -> "green";
            default -> "blue";
        };
    }
<<<<<<< HEAD
=======
    // Calculate trust score based on real activity
public Map<String, Object> getTrustScore(String email) {
    List<Post> userPosts = postRepository.findByPostedBy(email);

    int totalPosts = userPosts.size();
    int totalUpvotes = userPosts.stream()
        .mapToInt(Post::getUpvotes)
        .sum();

    // Formula: posts contribute 5 points each, upvotes contribute 2 points each
    // Capped at 100
    int score = Math.min(100, (totalPosts * 5) + (totalUpvotes * 2));

    // Badge based on score
    String badge;
    if (score >= 80) badge = "🏆 Trusted Reporter";
    else if (score >= 50) badge = "⭐ Active Contributor";
    else if (score >= 20) badge = "🌱 Growing Member";
    else badge = "🆕 New Member";

    Map<String, Object> result = new HashMap<>();
    result.put("score", score);
    result.put("badge", badge);
    result.put("totalPosts", totalPosts);
    result.put("totalUpvotes", totalUpvotes);

    return result;
}
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
}