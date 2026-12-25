package com.locallens.backend.controller;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
import com.locallens.backend.service.PostRules;
import com.locallens.backend.service.PostService;
import com.locallens.backend.service.RewardService;
import com.locallens.backend.service.VoteService;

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

    @Autowired
    private VoteService voteService;

    // ============================================================
    // READ  (other members' email addresses are never sent)
    // ============================================================

    @GetMapping
    public ResponseEntity<List<Post>> getAllPosts(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(maskPosts(postService.getAllPosts(), getEmailOrNull(authHeader)));
    }

    // Feed: similar reports of the same incident are grouped into one card.
    // Each card also says what YOU voted ("myVote" = confirm, deny or null, and "myUpvote").
    @GetMapping("/merged")
    public ResponseEntity<List<Map<String, Object>>> getMergedPosts(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String me = getEmailOrNull(authHeader);

        List<Post> allPosts = postRepository.findAllByOrderByCreatedAtDesc();
        List<Map<String, Object>> cards = postService.mergeSimilarPosts(allPosts);
        cards = rewardService.withReporterInfo(cards);   // names and badges
        cards = moderationService.withFlagInfo(cards);   // flag counts and "under review"

        Map<Long, String> myVerdict = new HashMap<>();
        Set<Long> myUpvotes = new HashSet<>();
        if (me != null) {
            for (PostVerification v : verificationRepository.findByUserEmail(me)) {
                if ("upvote".equals(v.getAction())) myUpvotes.add(v.getPostId());
                else myVerdict.put(v.getPostId(), v.getAction());
            }
        }

        for (Map<String, Object> card : cards) {
            hideOtherMembers(card, me);
            Object id = card.get("id");
            card.put("myVote", id instanceof Long a ? myVerdict.get(a) : null);
            card.put("myUpvote", id instanceof Long b && myUpvotes.contains(b));
        }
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
        Map<String, String> error = new HashMap<>();
        String problem = checkReport(post);
        if (problem != null) {
            error.put("error", problem);
            return ResponseEntity.status(400).body(error);
        }
        post.setContent(post.getContent().trim());
        post.setArea(post.getArea().trim());
        post.setCategory(post.getCategory().trim());

        String email = getEmailOrNull(authHeader);
        post.setPostedBy(email != null ? email : "anonymous");

        try {
            Post saved = postService.createPost(post);
            List<Post> group = postService.findGroup(saved);
            saved.setSimilarCount(Math.max(0, group.size() - 1));
            return ResponseEntity.ok(saved);
        } catch (ResponseStatusException e) {
            error.put("error", e.getReason() == null ? "Could not create the report" : e.getReason());
            return ResponseEntity.status(e.getStatusCode()).body(error);
        }
    }

    // Only the real author may edit, and only until neighbours have voted or commented on the incident.
    @PutMapping("/{id}")
    public ResponseEntity<?> editPost(
        @PathVariable Long id,
        @RequestBody Post updatedPost,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> error = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            error.put("error", "Please login to edit a report");
            return ResponseEntity.status(401).body(error);
        }

        Post existing = postRepository.findById(id).orElse(null);
        if (existing == null) {
            error.put("error", "Report not found");
            return ResponseEntity.status(404).body(error);
        }
        if (!PostRules.isOwner(existing.getPostedBy(), email)) {
            error.put("error", "Only the author can edit this report");
            return ResponseEntity.status(403).body(error);
        }

        // has anyone in this incident responded yet?
        int confirmed = 0;
        int denied = 0;
        int upvotes = 0;
        int comments = 0;
        for (Post p : postService.findGroup(existing)) {
            confirmed += p.getConfirmedCount();
            denied += p.getDeniedCount();
            upvotes += p.getUpvotes() == null ? 0 : p.getUpvotes();
            comments += commentRepository.findByPostIdOrderByCreatedAtAsc(p.getId()).size();
        }
        String blocked = PostRules.editBlockReason(confirmed, denied, upvotes, comments);
        if (blocked != null) {
            error.put("error", blocked);
            return ResponseEntity.status(409).body(error);
        }

        String problem = checkReport(updatedPost);
        if (problem != null) {
            error.put("error", problem);
            return ResponseEntity.status(400).body(error);
        }
        updatedPost.setContent(updatedPost.getContent().trim());
        updatedPost.setArea(updatedPost.getArea().trim());
        updatedPost.setCategory(updatedPost.getCategory().trim());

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
            if (PostRules.isOwner(p.getPostedBy(), email)) mine.add(p);
        }
        if (PostRules.isOwner(post.getPostedBy(), email) && mine.stream().noneMatch(p -> p.getId().equals(post.getId()))) {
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
    // VOTING: login required; one vote per member (also enforced by the database)
    //   confirm / deny: the same button again takes your vote back, the other button switches it,
    //   until the community has decided the report. upvote: click again to remove it.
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

        try {
            return ResponseEntity.ok(voteService.cast(id, email, action).post());
        } catch (ResponseStatusException e) {
            error.put("error", e.getReason() == null ? "Could not record your vote" : e.getReason());
            return ResponseEntity.status(e.getStatusCode()).body(error);
        } catch (DataIntegrityViolationException e) {
            error.put("error", "Your vote was already recorded.");
            return ResponseEntity.status(409).body(error);
        }
    }

    // ============================================================
    // HELPERS
    // ============================================================

    // content 10-500 characters, a location, and a category (unknown categories are allowed but get the plain style)
    private String checkReport(Post p) {
        if (p == null) return "The report is empty.";
        String category = p.getCategory() == null ? "" : p.getCategory().trim();
        if (category.isEmpty()) return "Choose a category.";
        return PostRules.validate(p.getContent(), PostRules.CATEGORIES.contains(category) ? category : "General", p.getArea());
    }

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