package com.locallens.backend.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
import org.springframework.web.bind.annotation.RestController;

import com.locallens.backend.model.Comment;
import com.locallens.backend.model.Post;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.security.JwtUtil;
import com.locallens.backend.service.AiService;
import com.locallens.backend.service.ModerationService;
import com.locallens.backend.service.PostService;

@RestController
@RequestMapping("/api/comments")
@CrossOrigin(origins = {"http://localhost:3000", "https://locallens-nccs.onrender.com"})
public class CommentController {

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private AiService aiService;

    @Autowired
    private PostService postService;

    @Autowired
    private ModerationService moderationService;

    // GET comments + support/dispute counts. Other members' email addresses are never sent.
    @GetMapping("/post/{postId}")
    public ResponseEntity<Map<String, Object>> getComments(
        @PathVariable Long postId,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        String me = getEmailOrNull(authHeader);
        List<Comment> comments = commentRepository.findByPostIdOrderByCreatedAtAsc(postId);

        Long supports = commentRepository.countByPostIdAndAiVerdict(postId, "Supports");
        Long disputes = commentRepository.countByPostIdAndAiVerdict(postId, "Disputes");

        String likelihood;
        long total = supports + disputes;
        if (total == 0) {
            likelihood = "Unverified";
        } else {
            double ratio = (double) supports / total;
            if (ratio >= 0.7) likelihood = "More Likely Happened";
            else if (ratio <= 0.3) likelihood = "Less Likely Happened";
            else likelihood = "Unclear / Mixed Reports";
        }

        List<Map<String, Object>> safe = new ArrayList<>();
        for (Comment c : comments) safe.add(toSafe(c, me));

        Map<String, Object> response = new HashMap<>();
        response.put("comments", safe);
        response.put("supports", supports);
        response.put("disputes", disputes);
        response.put("likelihood", likelihood);
        return ResponseEntity.ok(response);
    }

    // ADD comment: login required, ONE comment per user, reporters can't comment on their own incident.
    // If the AI is down the comment is still saved (the verdict is simply Neutral).
    @PostMapping("/post/{postId}")
    public ResponseEntity<?> addComment(
        @PathVariable Long postId,
        @RequestBody Map<String, String> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> error = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            error.put("error", "Please login to comment");
            return ResponseEntity.status(401).body(error);
        }

        String text = body.get("text") == null ? "" : body.get("text").trim();
        String problem = checkText(text);
        if (problem != null) {
            error.put("error", problem);
            return ResponseEntity.status(400).body(error);
        }

        Post post = postRepository.findById(postId).orElse(null);
        if (post == null) {
            error.put("error", "Post not found");
            return ResponseEntity.status(404).body(error);
        }

        // Anyone who reported this incident (even in different words) can't comment on it
        if (email.equalsIgnoreCase(post.getPostedBy()) || postService.getGroupReporters(post).contains(email)) {
            error.put("error", "You reported this - other people verify it");
            return ResponseEntity.status(400).body(error);
        }

        if (commentRepository.existsByPostIdAndCommentedBy(postId, email)) {
            error.put("error", "You already commented on this report");
            return ResponseEntity.status(400).body(error);
        }

        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setText(text);
        comment.setCommentedBy(email);
        comment.setAiVerdict(analyse(post.getContent(), text, "Neutral"));

        try {
            return ResponseEntity.ok(toSafe(commentRepository.save(comment), email));
        } catch (DataIntegrityViolationException e) {
            error.put("error", "You already commented on this report");
            return ResponseEntity.status(409).body(error);
        }
    }

    // EDIT: only the author; the text is analysed again
    @PutMapping("/{id}")
    public ResponseEntity<?> editComment(
        @PathVariable Long id,
        @RequestBody Map<String, String> body,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> error = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            error.put("error", "Please login");
            return ResponseEntity.status(401).body(error);
        }

        Comment comment = commentRepository.findById(id).orElse(null);
        if (comment == null) {
            error.put("error", "Comment not found");
            return ResponseEntity.status(404).body(error);
        }
        if (!email.equalsIgnoreCase(comment.getCommentedBy())) {
            error.put("error", "You can only edit your own comment");
            return ResponseEntity.status(403).body(error);
        }

        String text = body.get("text") == null ? "" : body.get("text").trim();
        String problem = checkText(text);
        if (problem != null) {
            error.put("error", problem);
            return ResponseEntity.status(400).body(error);
        }

        Post post = postRepository.findById(comment.getPostId()).orElse(null);
        comment.setText(text);
        if (post != null) comment.setAiVerdict(analyse(post.getContent(), text, comment.getAiVerdict()));

        return ResponseEntity.ok(toSafe(commentRepository.save(comment), email));
    }

    // DELETE: login required; only the author (or an admin) may delete a comment
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteComment(
        @PathVariable Long id,
        @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, String> response = new HashMap<>();

        String email = getEmailOrNull(authHeader);
        if (email == null) {
            response.put("error", "Please login");
            return ResponseEntity.status(401).body(response);
        }

        Comment comment = commentRepository.findById(id).orElse(null);
        if (comment == null) {
            response.put("error", "Comment not found");
            return ResponseEntity.status(404).body(response);
        }

        if (!email.equalsIgnoreCase(comment.getCommentedBy()) && !moderationService.isAdmin(email)) {
            response.put("error", "You can only delete your own comment");
            return ResponseEntity.status(403).body(response);
        }

        commentRepository.deleteById(id);
        response.put("message", "Deleted");
        return ResponseEntity.ok(response);
    }

    // ---------------- helpers ----------------

    private String checkText(String text) {
        if (text.isEmpty()) return "Comment cannot be empty";
        if (text.length() > 300) return "Comment is too long (max 300 characters)";
        return null;
    }

    // AI problems never block commenting: any failure falls back to the given default
    private String analyse(String postContent, String text, String fallback) {
        try {
            String verdict = aiService.analyzeComment(postContent, text);
            return verdict == null ? fallback : verdict;
        } catch (Exception e) {
            return fallback;
        }
    }

    private Map<String, Object> toSafe(Comment c, String me) {
        boolean mine = me != null && me.equalsIgnoreCase(c.getCommentedBy());
        Map<String, Object> m = new HashMap<>();
        m.put("id", c.getId());
        m.put("postId", c.getPostId());
        m.put("text", c.getText());
        m.put("aiVerdict", c.getAiVerdict());
        m.put("createdAt", c.getCreatedAt());
        m.put("commentedBy", mine ? c.getCommentedBy() : "Member");
        m.put("mine", mine);
        return m;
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