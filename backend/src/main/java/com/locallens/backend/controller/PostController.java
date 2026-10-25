
package com.locallens.backend.controller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
import org.springframework.web.multipart.MultipartFile;

import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AiService;
import com.locallens.backend.service.PostService;

@RestController
@RequestMapping("/api/posts")
@CrossOrigin(origins = {
    "http://localhost:3000",
    "https://locallens-nccs.onrender.com"
})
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

    // ============================================================
    // READ POSTS
    // ============================================================

    // GET ALL POSTS
    @GetMapping
    public ResponseEntity<List<Post>> getAllPosts() {
        return ResponseEntity.ok(postService.getAllPosts());
    }

    // GET MERGED POSTS
    // Similar reports are grouped together
    @GetMapping("/merged")
    public ResponseEntity<List<Map<String, Object>>> getMergedPosts() {

        List<Post> allPosts =
                postRepository.findAllByOrderByCreatedAtDesc();

        List<Map<String, Object>> merged =
                postService.mergeSimilarPosts(allPosts);

        return ResponseEntity.ok(merged);
    }

    // GET POSTS BY AREA
    @GetMapping("/area/{area}")
    public ResponseEntity<List<Post>> getPostsByArea(
            @PathVariable String area) {

        return ResponseEntity.ok(
                postService.getPostsByArea(area)
        );
    }

    // GET POST STATISTICS
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Long>> getStats() {

        long total = postService.getTotalPosts();

        long verified =
                postRepository.countByCredibility("Likely Real");

        Map<String, Long> stats = new HashMap<>();

        stats.put("totalPosts", total);
        stats.put("emergencies", postService.getEmergencyCount());
        stats.put("areasActive", postService.getUniqueAreasCount());

        stats.put(
                "verifiedPercent",
                total == 0
                        ? 0L
                        : Math.round(verified * 100.0 / total)
        );

        return ResponseEntity.ok(stats);
    }

    // GET AI AREA SUMMARY
    @GetMapping("/summary")
    public ResponseEntity<Map<String, String>> getAiSummary(
            @RequestParam(required = false) String area) {

        List<Post> posts;

        if (area == null || area.equalsIgnoreCase("all")) {

            posts = postRepository.findAllByOrderByCreatedAtDesc();

        } else {

            posts = postRepository.findByAreaIgnoreCase(area);
        }

        String summary =
                aiService.generateAreaSummary(posts, area);

        Map<String, String> response = new HashMap<>();

        response.put("summary", summary);
        response.put(
                "area",
                area == null ? "All Areas" : area
        );

        return ResponseEntity.ok(response);
    }

    // GET USER TRUST SCORE
    @GetMapping("/trust-score")
    public ResponseEntity<Map<String, Object>> getTrustScore(
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        Map<String, Object> response = new HashMap<>();

        String email = getEmailOrNull(authHeader);

        if (email == null) {

            response.put(
                    "error",
                    "Please login to see your trust score"
            );

            return ResponseEntity.ok(response);
        }

        return ResponseEntity.ok(
                postService.getTrustScore(email)
        );
    }

    // GET NOTIFICATIONS
    @GetMapping("/notifications")
    public ResponseEntity<Map<String, Object>> getNotifications(
            @RequestParam String city,
            @RequestParam(required = false) String since) {

        List<Post> areaPosts =
                postService.getPostsByArea(city);

        long emergencyCount = areaPosts.stream()
                .filter(post ->
                        "Emergency".equals(post.getCategory())
                        || "Flood".equals(post.getCategory())
                )
                .count();

        Map<String, Object> response = new HashMap<>();

        response.put("count", emergencyCount);
        response.put("city", city);

        return ResponseEntity.ok(response);
    }

    // ============================================================
    // CREATE POST
    // ============================================================

    @PostMapping
    public ResponseEntity<Post> createPost(
            @RequestBody Post post,
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        String email = getEmailOrNull(authHeader);

        post.setPostedBy(
                email != null ? email : "anonymous"
        );

        return ResponseEntity.ok(
                postService.createPost(post)
        );
    }

    // ============================================================
    // EDIT POST
    // ============================================================

    @PutMapping("/{id}")
    public ResponseEntity<?> editPost(
            @PathVariable Long id,
            @RequestBody Post updatedPost,
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        Map<String, String> error = new HashMap<>();

        String email = getEmailOrNull(authHeader);

        if (email == null) {

            error.put("error", "Login required");

            return ResponseEntity.status(403).body(error);
        }

        try {

            Post edited =
                    postService.editPost(id, updatedPost, email);

            return ResponseEntity.ok(edited);

        } catch (Exception e) {

            error.put(
                    "error",
                    "Could not edit: " + e.getMessage()
            );

            return ResponseEntity.status(403).body(error);
        }
    }

    // ============================================================
    // DELETE POST
    // ============================================================

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePost(
            @PathVariable Long id) {

        postService.deletePost(id);

        return ResponseEntity.ok().build();
    }

    // ============================================================
    // VOTING
    // ============================================================

    // UPVOTE POST
    @PutMapping("/{id}/upvote")
    public ResponseEntity<?> upvotePost(
            @PathVariable Long id,
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        return castVote(id, authHeader, "upvote");
    }

    // CONFIRM POST
    @PutMapping("/{id}/confirm")
    public ResponseEntity<?> confirmPost(
            @PathVariable Long id,
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        return castVote(id, authHeader, "confirm");
    }

    // DENY POST
    @PutMapping("/{id}/deny")
    public ResponseEntity<?> denyPost(
            @PathVariable Long id,
            @RequestHeader(
                    value = "Authorization",
                    required = false
            ) String authHeader) {

        return castVote(id, authHeader, "deny");
    }

    // COMMON VOTING LOGIC
    private ResponseEntity<?> castVote(
            Long id,
            String authHeader,
            String action) {

        Map<String, String> error = new HashMap<>();

        // Login required
        String email = getEmailOrNull(authHeader);

        if (email == null) {

            error.put("error", "Please login to vote");

            return ResponseEntity.status(401).body(error);
        }

        // Find post
        Post post = postRepository.findById(id).orElse(null);

        if (post == null) {

            error.put("error", "Post not found");

            return ResponseEntity.status(404).body(error);
        }

        // Reporters cannot verify their own incident
        if (email.equals(post.getPostedBy())
                || postService.getGroupReporters(post).contains(email)) {

            error.put(
                    "error",
                    "You reported this - other people verify it"
            );

            return ResponseEntity.badRequest().body(error);
        }

        // UPVOTE
        if ("upvote".equals(action)) {

            boolean alreadyUpvoted =
                    verificationRepository
                            .existsByPostIdAndUserEmailAndAction(
                                    id, email, "upvote"
                            );

            if (alreadyUpvoted) {

                error.put(
                        "error",
                        "You already upvoted this report"
                );

                return ResponseEntity.badRequest().body(error);
            }

            post.setUpvotes(post.getUpvotes() + 1);

        } else {

            // CONFIRM / DENY
            boolean alreadyVoted =
                    verificationRepository
                            .existsByPostIdAndUserEmailAndActionIn(
                                    id,
                                    email,
                                    List.of("confirm", "deny")
                            );

            if (alreadyVoted) {

                error.put(
                        "error",
                        "You already voted on this report"
                );

                return ResponseEntity.badRequest().body(error);
            }

            if ("confirm".equals(action)) {

                post.setConfirmedCount(
                        post.getConfirmedCount() + 1
                );

            } else if ("deny".equals(action)) {

                post.setDeniedCount(
                        post.getDeniedCount() + 1
                );
            }
        }

        // Save updated post
        postRepository.save(post);

        // Save voting record
        PostVerification verification =
                new PostVerification();

        verification.setPostId(id);
        verification.setUserEmail(email);
        verification.setAction(action);

        verificationRepository.save(verification);

        return ResponseEntity.ok(post);
    }

    // ============================================================
    // UPLOAD IMAGE
    // ============================================================

    @PostMapping("/{id}/image")
    public ResponseEntity<Map<String, String>> uploadImage(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {

        Map<String, String> response = new HashMap<>();

        try {

            if (file == null || file.isEmpty()) {

                response.put("error", "Please select an image");

                return ResponseEntity.badRequest().body(response);
            }

            // Create upload directory
            String uploadDir = "uploads/";

            Files.createDirectories(
                    Paths.get(uploadDir)
            );

            // Create unique filename
            String originalFileName =
                    file.getOriginalFilename() == null
                            ? "image"
                            : Paths.get(file.getOriginalFilename())
                                    .getFileName()
                                    .toString();

            String fileName =
                    id + "_"
                    + System.currentTimeMillis()
                    + "_"
                    + originalFileName;

            Path filePath =
                    Paths.get(uploadDir, fileName);

            // Save image
            Files.write(
                    filePath,
                    file.getBytes()
            );

            // Find post
            Post post = postRepository.findById(id)
                    .orElseThrow(
                            () -> new RuntimeException("Post not found")
                    );

            // Update image URL
            post.setImageUrl("/uploads/" + fileName);

            postRepository.save(post);

            response.put(
                    "imageUrl",
                    "/uploads/" + fileName
            );

            return ResponseEntity.ok(response);

        } catch (Exception e) {

            response.put(
                    "error",
                    "Upload failed: " + e.getMessage()
            );

            return ResponseEntity.status(500).body(response);
        }
    }

    // ============================================================
    // HELPER
    // ============================================================

    // Extract logged-in email from JWT
    private String getEmailOrNull(String authHeader) {

        if (authHeader == null
                || !authHeader.startsWith("Bearer ")) {

            return null;
        }

        try {

            return jwtUtil.extractEmail(
                    authHeader.substring(7)
            );

        } catch (Exception e) {

            return null;
        }
    }
}
