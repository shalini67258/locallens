package com.locallens.backend.controller;

<<<<<<< HEAD
=======
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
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
<<<<<<< HEAD
=======
import org.springframework.web.multipart.MultipartFile;
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0

import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AiService;
import com.locallens.backend.service.PostService;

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
    private AiService aiService;

    @Autowired
    private PostRepository postRepository;

<<<<<<< HEAD
    // ============================================================
    // READ
    // ============================================================

=======
    // GET ALL POSTS
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @GetMapping
    public ResponseEntity<List<Post>> getAllPosts() {
        return ResponseEntity.ok(postService.getAllPosts());
    }

<<<<<<< HEAD
    // Feed: similar reports of the same incident are grouped into one card
    @GetMapping("/merged")
    public ResponseEntity<List<Map<String, Object>>> getMergedPosts() {
        List<Post> allPosts = postRepository.findAllByOrderByCreatedAtDesc();
        return ResponseEntity.ok(postService.mergeSimilarPosts(allPosts));
    }

=======
    // GET MERGED POSTS - groups duplicate reports together
    @GetMapping("/merged")
    public ResponseEntity<List<Map<String, Object>>> getMergedPosts() {
        List<Post> allPosts = postService.getAllPosts();
        List<Map<String, Object>> merged = postService.mergeSimilarPosts(allPosts);
        return ResponseEntity.ok(merged);
    }

    // GET POSTS BY AREA
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @GetMapping("/area/{area}")
    public ResponseEntity<List<Post>> getPostsByArea(@PathVariable String area) {
        return ResponseEntity.ok(postService.getPostsByArea(area));
    }

<<<<<<< HEAD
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

=======
    // GET REAL STATS
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Long>> getStats() {
        Map<String, Long> stats = new HashMap<>();
        stats.put("totalPosts", postService.getTotalPosts());
        stats.put("emergencies", postService.getEmergencyCount());
        stats.put("areasActive", postService.getUniqueAreasCount());
        return ResponseEntity.ok(stats);
    }

    // GET AI SUMMARY
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @GetMapping("/summary")
    public ResponseEntity<Map<String, String>> getAiSummary(
        @RequestParam(required = false) String area
    ) {
<<<<<<< HEAD
        List<Post> posts = (area == null || area.equalsIgnoreCase("all"))
            ? postRepository.findAllByOrderByCreatedAtDesc()
            : postRepository.findByAreaIgnoreCase(area);

        Map<String, String> response = new HashMap<>();
        response.put("summary", aiService.generateAreaSummary(posts, area));
=======
        List<Post> posts;
        if (area == null || area.equalsIgnoreCase("all")) {
            posts = postService.getAllPosts();
        } else {
            posts = postService.getPostsByArea(area);
        }
        String summary = aiService.generateAreaSummary(posts, area);
        Map<String, String> response = new HashMap<>();
        response.put("summary", summary);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
        response.put("area", area == null ? "All Areas" : area);
        return ResponseEntity.ok(response);
    }

<<<<<<< HEAD
=======
    // GET TRUST SCORE
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @GetMapping("/trust-score")
    public ResponseEntity<Map<String, Object>> getTrustScore(
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = new HashMap<>();
<<<<<<< HEAD
        String email = getEmailOrNull(authHeader);
        if (email == null) {
            response.put("error", "Please login to see your trust score");
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.ok(postService.getTrustScore(email));
    }

=======
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            response.put("error", "Please login to see your trust score");
            return ResponseEntity.ok(response);
        }
        try {
            String token = authHeader.substring(7);
            String email = jwtUtil.extractEmail(token);
            Map<String, Object> data = postService.getTrustScore(email);
            return ResponseEntity.ok(data);
        } catch (Exception e) {
            response.put("error", "Invalid session, please login again");
            return ResponseEntity.ok(response);
        }
    }

    // GET NOTIFICATIONS
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @GetMapping("/notifications")
    public ResponseEntity<Map<String, Object>> getNotifications(
        @RequestParam String city,
        @RequestParam(required = false) String since
    ) {
        List<Post> areaPosts = postService.getPostsByArea(city);
        long emergencyCount = areaPosts.stream()
            .filter(p -> "Emergency".equals(p.getCategory()) || "Flood".equals(p.getCategory()))
            .count();
        Map<String, Object> response = new HashMap<>();
        response.put("count", emergencyCount);
        response.put("city", city);
        return ResponseEntity.ok(response);
    }

<<<<<<< HEAD
    // ============================================================
    // CREATE / EDIT / DELETE
    // ============================================================

=======
    // CREATE POST
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @PostMapping
    public ResponseEntity<Post> createPost(
        @RequestBody Post post,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
<<<<<<< HEAD
        String email = getEmailOrNull(authHeader);
        post.setPostedBy(email != null ? email : "anonymous");
        return ResponseEntity.ok(postService.createPost(post));
    }

=======
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                String token = authHeader.substring(7);
                String email = jwtUtil.extractEmail(token);
                post.setPostedBy(email);
            } catch (Exception e) {
                post.setPostedBy("anonymous");
            }
        } else {
            post.setPostedBy("anonymous");
        }
        return ResponseEntity.ok(postService.createPost(post));
    }

    // UPVOTE POST - one time per user
    @PutMapping("/{id}/upvote")
    public ResponseEntity<?> upvotePost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrAnonymous(authHeader);
        Map<String, String> error = new HashMap<>();

        if (verificationRepository.findByPostIdAndUserEmailAndAction(id, email, "upvote").isPresent()) {
            error.put("error", "You already upvoted this report");
            return ResponseEntity.status(400).body(error);
        }

        Post post = postService.upvotePost(id);

        PostVerification v = new PostVerification();
        v.setPostId(id);
        v.setUserEmail(email);
        v.setAction("upvote");
        verificationRepository.save(v);

        return ResponseEntity.ok(post);
    }

    // CONFIRM POST - one time per user
    @PutMapping("/{id}/confirm")
    public ResponseEntity<?> confirmPost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrAnonymous(authHeader);
        Map<String, String> error = new HashMap<>();

        if (verificationRepository.findByPostIdAndUserEmailAndAction(id, email, "confirm").isPresent()) {
            error.put("error", "You already voted on this report");
            return ResponseEntity.status(400).body(error);
        }

        Post post = postRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));
        post.setConfirmedCount(post.getConfirmedCount() + 1);
        postRepository.save(post);

        PostVerification v = new PostVerification();
        v.setPostId(id);
        v.setUserEmail(email);
        v.setAction("confirm");
        verificationRepository.save(v);

        return ResponseEntity.ok(post);
    }

    // DENY POST - one time per user
    @PutMapping("/{id}/deny")
    public ResponseEntity<?> denyPost(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String email = getEmailOrAnonymous(authHeader);
        Map<String, String> error = new HashMap<>();

        if (verificationRepository.findByPostIdAndUserEmailAndAction(id, email, "deny").isPresent()) {
            error.put("error", "You already voted on this report");
            return ResponseEntity.status(400).body(error);
        }

        Post post = postRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));
        post.setDeniedCount(post.getDeniedCount() + 1);
        postRepository.save(post);

        PostVerification v = new PostVerification();
        v.setPostId(id);
        v.setUserEmail(email);
        v.setAction("deny");
        verificationRepository.save(v);

        return ResponseEntity.ok(post);
    }

    // Helper - get logged in email, or a unique anonymous id
    private String getEmailOrAnonymous(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                return jwtUtil.extractEmail(authHeader.substring(7));
            } catch (Exception e) {
                return "anonymous_" + System.currentTimeMillis();
            }
        }
        return "anonymous_" + System.currentTimeMillis();
    }

    // EDIT POST
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @PutMapping("/{id}")
    public ResponseEntity<?> editPost(
        @PathVariable Long id,
        @RequestBody Post updatedPost,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> error = new HashMap<>();
<<<<<<< HEAD
        String email = getEmailOrNull(authHeader);
        if (email == null) {
=======
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
            error.put("error", "Login required");
            return ResponseEntity.status(403).body(error);
        }
        try {
<<<<<<< HEAD
            return ResponseEntity.ok(postService.editPost(id, updatedPost, email));
=======
            String email = jwtUtil.extractEmail(authHeader.substring(7));
            Post edited = postService.editPost(id, updatedPost, email);
            return ResponseEntity.ok(edited);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
        } catch (Exception e) {
            error.put("error", "Could not edit: " + e.getMessage());
            return ResponseEntity.status(403).body(error);
        }
    }

<<<<<<< HEAD
=======
    // DELETE POST
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePost(@PathVariable Long id) {
        postService.deletePost(id);
        return ResponseEntity.ok().build();
    }

<<<<<<< HEAD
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
    // HELPER
    // ============================================================

    private String getEmailOrNull(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            return jwtUtil.extractEmail(authHeader.substring(7));
        } catch (Exception e) {
            return null;
=======
    // UPLOAD IMAGE
    @PostMapping("/{id}/image")
    public ResponseEntity<Map<String, String>> uploadImage(
        @PathVariable Long id,
        @RequestParam("file") MultipartFile file
    ) {
        Map<String, String> response = new HashMap<>();
        try {
            String uploadDir = "uploads/";
            Files.createDirectories(Paths.get(uploadDir));
            String fileName = id + "_" + System.currentTimeMillis() + "_" + file.getOriginalFilename();
            Path filePath = Paths.get(uploadDir + fileName);
            Files.write(filePath, file.getBytes());

            Post post = postRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Post not found"));
            post.setImageUrl("/uploads/" + fileName);
            postRepository.save(post);

            response.put("imageUrl", "/uploads/" + fileName);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("error", "Upload failed: " + e.getMessage());
            return ResponseEntity.status(500).body(response);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
        }
    }
}