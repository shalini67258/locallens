package com.locallens.backend.controller;

import java.util.ArrayList;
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
        for (Comment c : comments) {
            boolean mine = me != null && me.equals(c.getCommentedBy());
            Map<String, Object> m = new HashMap<>();
            m.put("id", c.getId());
            m.put("postId", c.getPostId());
            m.put("text", c.getText());
            m.put("aiVerdict", c.getAiVerdict());
            m.put("createdAt", c.getCreatedAt());
            m.put("commentedBy", mine ? c.getCommentedBy() : "Member");
            m.put("mine", mine);
            safe.add(m);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("comments", safe);
        response.put("supports", supports);
        response.put("disputes", disputes);
        response.put("likelihood", likelihood);
        return ResponseEntity.ok(response);
    }

    // ADD comment: login required, ONE comment per user, reporters can't comment on their own incident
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

        String text = body.get("text");
        if (text == null || text.trim().isEmpty()) {
            error.put("error", "Comment cannot be empty");
            return ResponseEntity.status(400).body(error);
        }
        if (text.length() > 300) {
            error.put("error", "Comment is too long (max 300 characters)");
            return ResponseEntity.status(400).body(error);
        }

        Post post = postRepository.findById(postId).orElse(null);
        if (post == null) {
            error.put("error", "Post not found");
            return ResponseEntity.status(404).body(error);
        }

        // Anyone who reported this incident (even in different words) can't comment on it
        if (email.equals(post.getPostedBy()) || postService.getGroupReporters(post).contains(email)) {
            error.put("error", "You reported this - other people verify it");
            return ResponseEntity.status(400).body(error);
        }

        if (commentRepository.existsByPostIdAndCommentedBy(postId, email)) {
            error.put("error", "You already commented on this report");
            return ResponseEntity.status(400).body(error);
        }

        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setText(text.trim());
        comment.setCommentedBy(email);
        comment.setAiVerdict(aiService.analyzeComment(post.getContent(), text.trim()));

        return ResponseEntity.ok(commentRepository.save(comment));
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

        if (!email.equals(comment.getCommentedBy()) && !moderationService.isAdmin(email)) {
            response.put("error", "You can only delete your own comment");
            return ResponseEntity.status(403).body(response);
        }

        commentRepository.deleteById(id);
        response.put("message", "Deleted");
        return ResponseEntity.ok(response);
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