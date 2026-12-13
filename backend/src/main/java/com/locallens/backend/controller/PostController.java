package com.locallens.backend.controller;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AiService;
import com.locallens.backend.service.MemberId;
import com.locallens.backend.service.ModerationService;
import com.locallens.backend.service.PostService;
import com.locallens.backend.service.RewardService;

@RestController
@RequestMapping("/api/posts")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class PostController {

    @Autowired
    private PostService postService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PostVerificationRepository verificationRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private AiService aiService;

    @Autowired
    private RewardService rewardService;

    @Autowired
    private ModerationService moderationService;

    @Autowired
    private PostRepository postRepository;

    // ============================================================
    // READ  (other members' email addresses are never sent)
    // ============================================================

    @GetMapping
    public ResponseEntity<List<Post>> getAllPosts(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(maskPosts(postService.getAllPosts(), getEmailOrNull(authHeader)));
    }

    // Feed: similar reports of the same incident are grouped into one card
    @GetMapping("/merged")
    public ResponseEntity<List<Map<String, Object>>> getMergedPosts(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String me = getEmailOrNull(authHeader);

        List<Post> allPosts = postRepository.findAllByOrderByCreatedAtDesc();
        List<Map<String, Object>> cards = postService.mergeSimilarPosts(allPosts);
        cards = rewardService.withReporterInfo(cards);   // names and badges
        cards = moderationService.withFlagInfo(cards);   // flag counts and "under review"

        for (Map<String, Object> card : cards) hideOtherMembers(card, me);
        return ResponseEntity.ok(cards);
    }

    @GetMapping("/area/{area}")
    public ResponseEntity<List<Post>> getPostsByArea(
        @PathVariable String area,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(maskPosts(postService.getPostsByArea(area), getEmailOrNull(authHeader)));
    }

    // Real stats, including the real "AI verified" percentage
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Long>> getStats() {
        long total = postService.getTotalPosts();
        long verified = postRepository.countByCredibility("Likely Real");

        Map<String, Long> stats = new HashMap<>();
        stats.put("totalPosts", total);
        stats.put("emergencies", postService.getEmergencyCount());
        stats.put("areasActive", postService.getUniqueAreasCount());
        stats.put("verifiedPercent", total == 0 ? 0L : Math.round(verified * 100.0 / total));
        return ResponseEntity.ok(stats);
    }

    // old summary endpoint (the Home page now uses /api/summary)
    @GetMapping("/summary")
    public ResponseEntity<Map<String, String>> getAiSummary(
        @RequestParam(required = false) String area
    ) {
        List<Post> posts = (area == null || area.equalsIgnoreCase("all"))
            ? postRepository.findAllByOrderByCreatedAtDesc()
            : postRepository.findByAreaIgnoreCase(area);

        Map<String, String> response = new HashMap<>();
        response.put("summary", aiService.generateAreaSummary(posts, area));
        response.put("area", area == null ? "All Areas" : area);
        return ResponseEntity.ok(response);
    }

    // reporter reputation = reward points, level, reports, ledger and badges
    @GetMapping("/trust-score")
    public ResponseEntity<Map<String, Object>> getTrustScore(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            response.put("error", "Please login to see your trust score");
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.ok(rewardService.myStats(email));
    }

    // ============================================================
    // AREA ALERTS
    // ============================================================

    // Home bell: Emergency / Flood reports in this city in the last 24 hours
    @GetMapping("/notifications")
    public ResponseEntity<Map<String, Object>> getNotifications(@RequestParam String city) {
        Map<String, Object> response = new HashMap<>();
        response.put("city", city);

        if (city.trim().isEmpty()) {
            response.put("count", 0);
            return ResponseEntity.ok(response);
        }

        LocalDateTime since = LocalDateTime.now().minusHours(24);
        long count = postRepository
            .findByAreaContainingIgnoreCaseAndCreatedAtAfterOrderByCreatedAtDesc(city.trim(), since)
            .stream()
            .filter(p -> "Emergency".equals(p.getCategory()) || "Flood".equals(p.getCategory()))
            .count();

        response.put("count", count);
        return ResponseEntity.ok(response);
    }

    // Feed banner: new reports in the user's city since their last visit
    @GetMapping("/alerts")
    public ResponseEntity<Map<String, Object>> getAlerts(
        @RequestParam String city,
        @RequestParam(required = false) String since,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = now.minusHours(24); // first visit: look back 24 hours
        if (since != null && !since.isBlank()) {
            try {
                from = LocalDateTime.parse(since);
            } catch (Exception ignored) {
            }
        }

        String email = getEmailOrNull(authHeader);
        String cityKey = city.trim();

        List<Post> fresh = new ArrayList<>();
        if (!cityKey.isEmpty()) {
            for (Post p : postRepository
                    .findByAreaContainingIgnoreCaseAndCreatedAtAfterOrderByCreatedAtDesc(cityKey, from)) {
                if (email == null || !email.equals(p.getPostedBy())) fresh.add(p);
            }
        }

        long high = fresh.stream()
            .filter(p -> "High".equals(p.getSeverity()) || "Emergency".equals(p.getCategory()))
            .count();

        List<Map<String, Object>> latest = new ArrayList<>();
        for (Post p : fresh.stream().limit(3).toList()) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", p.getId());
            item.put("emoji", p.getEmoji());
            item.put("category", p.getCategory());
            item.put("severity", p.getSeverity());
            item.put("content", p.getContent());
            item.put("shortArea", p.getArea().split(",")[0].trim());
            item.put("createdAt", p.getCreatedAt());
            latest.add(item);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("city", cityKey);
        response.put("newCount", fresh.size());
        response.put("highCount", high);
        response.put("latest", latest);
        response.put("serverTime", now.toString());
        return ResponseEntity.ok(response);
    }

    // ============================================================
    // CREATE / EDIT / DELETE
    // ============================================================

    // A member can report an incident only once. The answer says how many people reported it
    // (similarCount = the others), so the app can tell you "you are the 3rd person to report this".
    @PostMapping
    public ResponseEntity<?> createPost(
        @RequestBody Post post,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrNull(authHeader);
        post.setPostedBy(email != null ? email : "anonymous");

        try {
            Post saved = postService.createPost(post);
            List<Post> group = postService.findGroup(saved);
            saved.setSimilarCount(Math.max(0, group.size() - 1));
            return ResponseEntity.ok(saved);
        } catch (ResponseStatusException e) {
            Map<String, String> error = new HashMap<>();
            error.put("error", e.getReason() == null ? "Could not create the report" : e.getReason());
            return ResponseEntity.status(e.getStatusCode()).body(error);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> editPost(
        @PathVariable Long id,
        @RequestBody Post updatedPost,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> error = new HashMap<>();
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            error.put("error", "Login required");
            return ResponseEntity.status(403).body(error);
        }
        try {
            return ResponseEntity.ok(postService.editPost(id, updatedPost, email));
        } catch (Exception e) {
            error.put("error", "Could not edit: " + e.getMessage());
            return ResponseEntity.status(403).body(error);
        }
    }

    // DELETE: login required. Removes only YOUR OWN report(s) in this card, plus their comments and votes.
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Map<String, String>> deletePost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> response = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            response.put("error", "Please login to delete a report");
            return ResponseEntity.status(401).body(response);
        }

        Post post = postRepository.findById(id).orElse(null);
        if (post == null) {
            response.put("error", "Report not found");
            return ResponseEntity.status(404).body(response);
        }

        // a merged card can hold several people's reports; you may only remove your own
        List<Post> mine = new ArrayList<>();
        for (Post p : postService.findGroup(post)) {
            if (email.equals(p.getPostedBy())) mine.add(p);
        }
        if (email.equals(post.getPostedBy()) && mine.stream().noneMatch(p -> p.getId().equals(post.getId()))) {
            mine.add(post);
        }
        if (mine.isEmpty()) {
            response.put("error", "Only the reporter can delete this report");
            return ResponseEntity.status(403).body(response);
        }

        for (Post p : mine) {
            commentRepository.deleteByPostId(p.getId());
            verificationRepository.deleteByPostId(p.getId());
            postRepository.delete(p);
        }

        response.put("message", "Deleted");
        return ResponseEntity.ok(response);
    }

    // ============================================================
    // VOTING: login required, one vote per user
    // ============================================================

    @PutMapping("/{id}/upvote")
    public ResponseEntity<?> upvotePost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return castVote(id, authHeader, "upvote");
    }

    @PutMapping("/{id}/confirm")
    public ResponseEntity<?> confirmPost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return castVote(id, authHeader, "confirm");
    }

    @PutMapping("/{id}/deny")
    public ResponseEntity<?> denyPost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return castVote(id, authHeader, "deny");
    }

    private ResponseEntity<?> castVote(Long id, String authHeader, String action) {
        Map<String, String> error = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            error.put("error", "Please login to vote");
            return ResponseEntity.status(401).body(error);
        }

        Post post = postRepository.findById(id).orElse(null);
        if (post == null) {
            error.put("error", "Post not found");
            return ResponseEntity.status(404).body(error);
        }

        // Anyone who reported this incident (even in different words) can't verify it
        if (email.equals(post.getPostedBy()) || postService.getGroupReporters(post).contains(email)) {
            error.put("error", "You reported this - other people verify it");
            return ResponseEntity.status(400).body(error);
        }

        if ("upvote".equals(action)) {
            if (verificationRepository.existsByPostIdAndUserEmailAndAction(id, email, "upvote")) {
                error.put("error", "You already upvoted this report");
                return ResponseEntity.status(400).body(error);
            }
            post.setUpvotes(post.getUpvotes() + 1);
        } else {
            // Confirm and Deny are ONE choice per user
            if (verificationRepository.existsByPostIdAndUserEmailAndActionIn(id, email, List.of("confirm", "deny"))) {
                error.put("error", "You already voted on this report");
                return ResponseEntity.status(400).body(error);
            }
            if ("confirm".equals(action)) post.setConfirmedCount(post.getConfirmedCount() + 1);
            else post.setDeniedCount(post.getDeniedCount() + 1);
        }
        postRepository.save(post);

        PostVerification v = new PostVerification();
        v.setPostId(id);
        v.setUserEmail(email);
        v.setAction(action);
        verificationRepository.save(v);

        return ResponseEntity.ok(post);
    }

    // ============================================================
    // PRIVACY HELPERS
    // ============================================================

    // other members' emails become "member"; your own email stays so the app knows which reports are yours
    private List<Post> maskPosts(List<Post> posts, String me) {
        List<Post> out = new ArrayList<>();
        for (Post p : posts) {
            Post copy = new Post();
            BeanUtils.copyProperties(p, copy);

            String by = p.getPostedBy();
            boolean anonymous = by == null || by.startsWith("anonymous");
            boolean mine = me != null && me.equalsIgnoreCase(by);
            if (!anonymous && !mine) copy.setPostedBy("member");

            out.add(copy);
        }
        return out;
    }

    // on a feed card: other reporters' emails become "member", names become "First L.",
    // and each real member gets an anonymous memberId so their public profile can be opened
    private void hideOtherMembers(Map<String, Object> card, String me) {
        List<String> emails = new ArrayList<>();
        if (card.get("reportedBy") instanceof List<?> list) {
            for (Object o : list) emails.add(o == null ? "" : o.toString());
        }

        List<String> masked = new ArrayList<>();
        for (String e : emails) {
            boolean anonymous = e.isBlank() || e.startsWith("anonymous");
            boolean mine = me != null && me.equalsIgnoreCase(e);
            masked.add(anonymous || mine ? e : "member");
        }
        card.put("reportedBy", masked);

        if (card.get("reporterInfo") instanceof List<?> infos) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (int i = 0; i < infos.size(); i++) {
                if (!(infos.get(i) instanceof Map<?, ?> raw)) continue;

                Map<String, Object> copy = new HashMap<>();
                raw.forEach((k, v) -> copy.put(String.valueOf(k), v));

                String email = i < emails.size() ? emails.get(i) : "";
                boolean anonymous = email.isBlank() || email.startsWith("anonymous");
                copy.put("name", shortName(String.valueOf(copy.get("name"))));
                copy.put("memberId", anonymous ? null : MemberId.of(email));
                out.add(copy);
            }
            card.put("reporterInfo", out);
        }
    }

    // "Shalini Aligeti" -> "Shalini A."
    private String shortName(String name) {
        if (name == null || name.isBlank() || name.equals("null")) return "Member";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0];
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    private String getEmailOrNull(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            return jwtUtil.extractEmail(authHeader.substring(7));
        } catch (Exception e) {
            return null;
        }
    }
}