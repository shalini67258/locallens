package com.locallens.backend.controller;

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

    // GET comments + support/dispute counts
    @GetMapping("/post/{postId}")
    public ResponseEntity<Map<String, Object>> getComments(@PathVariable Long postId) {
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

        Map<String, Object> response = new HashMap<>();
        response.put("comments", comments);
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

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteComment(@PathVariable Long id) {
        commentRepository.deleteById(id);
        return ResponseEntity.ok().build();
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