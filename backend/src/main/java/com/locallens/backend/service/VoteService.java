package com.locallens.backend.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;

// Casting, switching and taking back votes. The counters on a report are always recounted from the vote rows.
@Service
public class VoteService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostVerificationRepository verificationRepository;

    @Autowired
    private PostService postService;

    private static final List<String> VERDICTS = List.of("confirm", "deny");
    private static final List<String> UPVOTE = List.of("upvote");

    public record Outcome(Post post, String change) {
    }

    @Transactional
    public Outcome cast(Long postId, String email, String action) {
        if (!"confirm".equals(action) && !"deny".equals(action) && !"upvote".equals(action)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown vote.");
        }
        Post post = postRepository.findById(postId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found"));

        // anyone who reported this incident (even in different words) can't verify it
        boolean reporter = PostRules.isOwner(post.getPostedBy(), email);
        if (!reporter) {
            for (String r : postService.getGroupReporters(post)) {
                if (PostRules.isOwner(r, email)) {
                    reporter = true;
                    break;
                }
            }
        }
        if (reporter) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You reported this - other people verify it");
        }

        String change;

        if ("upvote".equals(action)) {
            List<PostVerification> existing = verificationRepository.findByPostIdAndUserEmailAndActionIn(postId, email, UPVOTE);
            if (existing.isEmpty()) {
                save(postId, email, "upvote");
                change = "added";
            } else {
                verificationRepository.deleteAll(existing);
                change = "removed";
            }
        } else {
            List<PostVerification> existing = verificationRepository.findByPostIdAndUserEmailAndActionIn(postId, email, VERDICTS);
            String current = existing.isEmpty() ? null : existing.get(0).getAction();

            List<Post> group = postService.findGroup(post);
            int confirmed = group.stream().mapToInt(Post::getConfirmedCount).sum();
            int denied = group.stream().mapToInt(Post::getDeniedCount).sum();

            switch (VoteRules.decide(action, current, VoteRules.decided(confirmed, denied))) {
                case ADD -> {
                    save(postId, email, action);
                    change = "added";
                }
                case SWITCH -> {
                    PostVerification v = existing.get(0);
                    v.setAction(action);
                    verificationRepository.save(v);
                    change = "switched";
                }
                case RETRACT -> {
                    verificationRepository.deleteAll(existing);
                    change = "removed";
                }
                default -> throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The community has already decided this report, so your vote is locked.");
            }
        }

        recount(post);
        return new Outcome(post, change);
    }

    private void save(Long postId, String email, String action) {
        PostVerification v = new PostVerification();
        v.setPostId(postId);
        v.setUserEmail(email);
        v.setAction(action);
        verificationRepository.save(v);
    }

    private void recount(Post post) {
        long id = post.getId();
        post.setConfirmedCount((int) verificationRepository.countByPostIdAndAction(id, "confirm"));
        post.setDeniedCount((int) verificationRepository.countByPostIdAndAction(id, "deny"));
        post.setUpvotes((int) verificationRepository.countByPostIdAndAction(id, "upvote"));
        postRepository.save(post);
    }

    // repairs any counter that does not match its vote rows (runs at startup); returns how many reports were fixed
    @Transactional
    public int recountAll() {
        int fixed = 0;
        for (Post p : postRepository.findAll()) {
            int c = (int) verificationRepository.countByPostIdAndAction(p.getId(), "confirm");
            int d = (int) verificationRepository.countByPostIdAndAction(p.getId(), "deny");
            int u = (int) verificationRepository.countByPostIdAndAction(p.getId(), "upvote");
            int currentUpvotes = p.getUpvotes() == null ? 0 : p.getUpvotes();
            if (p.getConfirmedCount() != c || p.getDeniedCount() != d || currentUpvotes != u) {
                p.setConfirmedCount(c);
                p.setDeniedCount(d);
                p.setUpvotes(u);
                postRepository.save(p);
                fixed++;
            }
        }
        return fixed;
    }
}