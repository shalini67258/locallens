package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.ModerationLog;
import com.locallens.backend.model.Post;
import com.locallens.backend.model.ReportFlag;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.ModerationLogRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.repository.ReportFlagRepository;

@Service
public class ModerationService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostService postService;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private PostVerificationRepository verificationRepository;

    @Autowired
    private ReportFlagRepository flagRepository;

    @Autowired
    private ModerationLogRepository logRepository;

    @Autowired
    private RewardService rewardService;

    // comma-separated admin emails, from configuration (APP_ADMIN_EMAILS). Empty = nobody is admin.
    @Value("${app.admin-emails:}")
    private String adminEmails;

    public boolean isAdmin(String email) {
        if (email == null || adminEmails == null || adminEmails.isBlank()) return false;
        for (String admin : adminEmails.split(",")) {
            if (admin.trim().equalsIgnoreCase(email.trim())) return true;
        }
        return false;
    }

    // ============================================================
    // MEMBERS: flag a report
    // ============================================================
    public Map<String, Object> flag(String email, Long postId, String reason, String note) {
        // flagging is earned: new accounts cannot gang up on a report
        if (rewardService.levelOf(email) < ReputationRules.MIN_LEVEL_TO_FLAG) {
            throw bad("Flagging unlocks at the Neighbour level ("
                + ReputationRules.LEVEL_POINTS[ReputationRules.MIN_LEVEL_TO_FLAG - 1]
                + " points). Post, verify and comment to earn points.");
        }

        if (reason == null || !ModerationPolicy.REASONS.contains(reason)) {
            throw bad("Choose a reason from the list");
        }
        String cleanNote = note == null ? "" : note.trim();
        if (cleanNote.length() > ModerationPolicy.MAX_NOTE_LENGTH) {
            throw bad("The note is too long (maximum " + ModerationPolicy.MAX_NOTE_LENGTH + " characters)");
        }

        Post post = postRepository.findById(postId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));

        // the reporter, and anyone who reported the same incident, cannot flag it
        if (email.equals(post.getPostedBy()) || postService.getGroupReporters(post).contains(email)) {
            throw bad("You reported this, so you cannot flag it");
        }
        if (flagRepository.existsByPostIdAndFlaggerEmail(postId, email)) {
            throw bad("You already flagged this report");
        }
        if (flagRepository.countByFlaggerEmailAndCreatedAtAfter(email, LocalDateTime.now().minusHours(24))
                >= ModerationPolicy.MAX_FLAGS_PER_USER_PER_DAY) {
            throw bad("You reached the daily flag limit");
        }

        ReportFlag f = new ReportFlag();
        f.setPostId(postId);
        f.setFlaggerEmail(email);
        f.setReason(reason);
        f.setNote(cleanNote);
        flagRepository.save(f);

        // how many different people have flagged this card (all its merged reports) now?
        List<Long> ids = postService.findGroup(post).stream().map(Post::getId).toList();
        long open = flagRepository.findByPostIdInAndStatus(ids, "OPEN").stream()
            .map(ReportFlag::getFlaggerEmail).distinct().count();

        Map<String, Object> result = new HashMap<>();
        result.put("flagged", true);
        result.put("flagCount", open);
        result.put("underReview", open >= ModerationPolicy.REVIEW_THRESHOLD);
        return result;
    }

    // adds "flagCount" and "underReview" to every feed card
    public List<Map<String, Object>> withFlagInfo(List<Map<String, Object>> cards) {
        Map<Long, Set<String>> flaggersByPost = new HashMap<>();
        for (ReportFlag f : flagRepository.findByStatus("OPEN")) {
            flaggersByPost.computeIfAbsent(f.getPostId(), k -> new HashSet<>()).add(f.getFlaggerEmail());
        }

        for (Map<String, Object> card : cards) {
            Set<String> flaggers = new HashSet<>();   // different PEOPLE across the card's merged reports
            if (card.get("allIds") instanceof List<?> ids) {
                for (Object o : ids) {
                    if (o instanceof Number n) {
                        flaggers.addAll(flaggersByPost.getOrDefault(n.longValue(), Set.of()));
                    }
                }
            }
            card.put("flagCount", flaggers.size());
            card.put("underReview", flaggers.size() >= ModerationPolicy.REVIEW_THRESHOLD);
        }
        return cards;
    }

    // ============================================================
    // ADMINS: review queue
    // ============================================================
    public List<Map<String, Object>> queue(String type) {
        List<Map<String, Object>> items = new ArrayList<>();

        if ("anonymous".equals(type)) {
            for (Post p : postRepository.findAllByOrderByCreatedAtDesc()) {
                String by = p.getPostedBy();
                if (by == null || by.startsWith("anonymous")) {
                    items.add(item(p, List.of()));
                    if (items.size() >= 50) break;
                }
            }
            return items;
        }

        Map<Long, List<ReportFlag>> byPost = flagRepository.findByStatus("OPEN").stream()
            .collect(Collectors.groupingBy(ReportFlag::getPostId));

        for (Map.Entry<Long, List<ReportFlag>> e : byPost.entrySet()) {
            Post p = postRepository.findById(e.getKey()).orElse(null);
            if (p == null) continue;   // already removed
            items.add(item(p, e.getValue()));
        }
        items.sort((a, b) -> Integer.compare(
            ((Number) b.get("flagCount")).intValue(), ((Number) a.get("flagCount")).intValue()));
        return items;
    }

    private Map<String, Object> item(Post p, List<ReportFlag> flags) {
        Map<String, Integer> reasons = new LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (ReportFlag f : flags) {
            reasons.merge(f.getReason(), 1, Integer::sum);
            if (f.getNote() != null && !f.getNote().isBlank() && notes.size() < 3) notes.add(f.getNote());
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("postId", p.getId());
        m.put("area", p.getArea());
        m.put("category", p.getCategory());
        m.put("emoji", p.getEmoji());
        m.put("content", p.getContent());
        m.put("reportedBy", p.getPostedBy());
        m.put("severity", p.getSeverity());
        m.put("credibility", p.getCredibility());
        m.put("createdAt", p.getCreatedAt());
        m.put("flagCount", flags.size());
        m.put("reasons", reasons);
        m.put("notes", notes);
        m.put("underReview", flags.size() >= ModerationPolicy.REVIEW_THRESHOLD);
        return m;
    }

    // ============================================================
    // ADMINS: actions (every one is written to the audit log)
    // ============================================================
    @Transactional
    public void remove(String adminEmail, Long postId, String note) {
        Post post = postRepository.findById(postId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));

        writeLog(adminEmail, "REMOVED", post, note);

        commentRepository.deleteByPostId(postId);
        verificationRepository.deleteByPostId(postId);
        flagRepository.deleteByPostId(postId);
        postRepository.delete(post);
    }

    @Transactional
    public int dismiss(String adminEmail, Long postId) {
        Post post = postRepository.findById(postId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));

        List<ReportFlag> open = flagRepository.findByPostIdAndStatus(postId, "OPEN");
        for (ReportFlag f : open) f.setStatus("DISMISSED");
        flagRepository.saveAll(open);

        writeLog(adminEmail, "DISMISSED", post, open.size() + " flag(s) dismissed");
        return open.size();
    }

    public List<Map<String, Object>> audit() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ModerationLog l : logRepository.findTop20ByOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("admin", l.getAdminEmail());
            m.put("action", l.getAction());
            m.put("postId", l.getPostId());
            m.put("reportedBy", l.getReportedBy());
            m.put("snapshot", l.getSnapshot());
            m.put("note", l.getNote());
            m.put("createdAt", l.getCreatedAt());
            list.add(m);
        }
        return list;
    }

    private void writeLog(String adminEmail, String action, Post post, String note) {
        ModerationLog entry = new ModerationLog();
        entry.setAdminEmail(adminEmail);
        entry.setAction(action);
        entry.setPostId(post.getId());
        entry.setReportedBy(post.getPostedBy());
        String text = post.getContent() == null ? "" : post.getContent();
        entry.setSnapshot(text.length() > 300 ? text.substring(0, 300) : text);
        entry.setNote(note == null ? null : (note.length() > 200 ? note.substring(0, 200) : note));
        logRepository.save(entry);
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}