package com.locallens.backend.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Comment;
import com.locallens.backend.model.ModerationLog;
import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.model.User;
import com.locallens.backend.model.UserProfile;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.ModerationLogRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.repository.UserProfileRepository;
import com.locallens.backend.repository.UserRepository;

// Counts every member's contributions from live data and applies CredibilityRules.
// Recalculated at most every 20 seconds, so the score follows new reports, votes and comments.
@Service
public class CredibilityService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostVerificationRepository verificationRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository profileRepository;

    @Autowired
    private ModerationLogRepository moderationLogRepository;

    @Autowired
    private IncidentGrouper incidentGrouper;

    // confirmations from accounts younger than this do not count in full (set it to 0 while testing with new accounts)
    @Value("${app.credibility.min-voter-age-hours:24}")
    private long minVoterAgeHours;

    private static final long CACHE_MS = 20_000L;
    private volatile Map<String, MemberStats> cached = Map.of();
    private volatile long cachedAt = 0;

    public record MemberStats(int posts, int firstReports, int mergedReports, int comments,
                              int confirmationsReceived, int upvotesReceived, int denialsReceived,
                              int trustedReports, int waitingReports, int rejectedReports,
                              int votesCast, int correctVotes, int wrongVotes,
                              CredibilityRules.Result credibility) {
    }

    private record TrustedReport(LocalDateTime at, List<String> confirmers) {
    }

    private static class Acc {
        int posts;
        int first;
        int merged;
        int confirmations;
        int upvotes;
        int denials;
        int rejected;
        int waiting;
        int suspicious;
        List<TrustedReport> trusted = new ArrayList<>();
    }

    public MemberStats of(String email) {
        MemberStats s = snapshot().get(lower(email));
        return s != null ? s : empty();
    }

    private MemberStats empty() {
        return new MemberStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            CredibilityRules.evaluate(new CredibilityRules.Evidence(0, 0, 0, 0, 0, 0, 0, 0, 0)));
    }

    private Map<String, MemberStats> snapshot() {
        if (System.currentTimeMillis() - cachedAt < CACHE_MS && !cached.isEmpty()) return cached;
        synchronized (this) {
            if (System.currentTimeMillis() - cachedAt < CACHE_MS && !cached.isEmpty()) return cached;
            cached = build();
            cachedAt = System.currentTimeMillis();
            return cached;
        }
    }

    private Map<String, MemberStats> build() {
        List<Post> posts = postRepository.findAll();
        List<List<Post>> incidents = incidentGrouper.groupAll(posts);
        int n = incidents.size();

        // which incident does each report belong to, and how did neighbours decide it?
        Map<Long, Integer> incidentOf = new HashMap<>();
        int[] confirmed = new int[n];
        int[] denied = new int[n];
        for (int i = 0; i < n; i++) {
            for (Post p : incidents.get(i)) {
                incidentOf.put(p.getId(), i);
                confirmed[i] += p.getConfirmedCount();
                denied[i] += p.getDeniedCount();
            }
        }
        boolean[] trusted = new boolean[n];
        boolean[] rejected = new boolean[n];
        for (int i = 0; i < n; i++) {
            trusted[i] = ReputationRules.isTrusted(confirmed[i], denied[i]);
            rejected[i] = ReputationRules.isRejected(confirmed[i], denied[i]);
        }

        // votes: who confirmed each incident, and did each voter end up on the community's side?
        List<Set<String>> confirmers = new ArrayList<>();
        for (int i = 0; i < n; i++) confirmers.add(new LinkedHashSet<>());
        Map<String, int[]> votes = new HashMap<>();   // {cast, correct, wrong}
        for (PostVerification v : verificationRepository.findAll()) {
            boolean confirm = "confirm".equals(v.getAction());
            boolean deny = "deny".equals(v.getAction());
            if (!confirm && !deny) continue;
            Integer idx = incidentOf.get(v.getPostId());
            if (idx == null) continue;

            String voter = lower(v.getUserEmail());
            int[] counts = votes.computeIfAbsent(voter, k -> new int[3]);
            counts[0]++;
            if (confirm) confirmers.get(idx).add(voter);
            if (trusted[idx] || rejected[idx]) {
                boolean correct = (trusted[idx] && confirm) || (rejected[idx] && deny);
                if (correct) counts[1]++;
                else counts[2]++;
            }
        }

        // how old is each account? (accounts without a recorded date are treated as established)
        Map<String, LocalDateTime> registered = new HashMap<>();
        for (UserProfile p : profileRepository.findAll()) registered.put(lower(p.getEmail()), p.getRegisteredAt());
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusHours(minVoterAgeHours);
        Predicate<String> qualifies = email -> {
            LocalDateTime r = registered.get(email);
            return r == null || !r.isAfter(cutoff);
        };

        Map<String, Integer> removedBy = new HashMap<>();
        for (ModerationLog log : moderationLogRepository.findAll()) {
            if ("REMOVED".equals(log.getAction()) && isReal(lower(log.getReportedBy()))) {
                removedBy.merge(lower(log.getReportedBy()), 1, Integer::sum);
            }
        }

        Map<String, Integer> commentsBy = new HashMap<>();
        for (Comment c : commentRepository.findAll()) {
            if (isReal(lower(c.getCommentedBy()))) commentsBy.merge(lower(c.getCommentedBy()), 1, Integer::sum);
        }

        // every report, grouped by its author
        Map<String, Acc> acc = new HashMap<>();
        for (int i = 0; i < n; i++) {
            List<Post> group = incidents.get(i);
            for (int k = 0; k < group.size(); k++) {
                Post p = group.get(k);
                String author = lower(p.getPostedBy());
                if (!isReal(author)) continue;

                Acc a = acc.computeIfAbsent(author, x -> new Acc());
                a.posts++;
                a.confirmations += p.getConfirmedCount();
                a.upvotes += p.getUpvotes() == null ? 0 : p.getUpvotes();
                a.denials += p.getDeniedCount();
                if ("Suspicious".equals(p.getCredibility())) a.suspicious++;

                if (k > 0) {          // not the first report of this incident: earns and costs nothing
                    a.merged++;
                    continue;
                }
                a.first++;
                if (trusted[i]) {
                    List<String> who = new ArrayList<>(confirmers.get(i));
                    who.remove(author);
                    a.trusted.add(new TrustedReport(p.getCreatedAt(), who));
                } else if (rejected[i]) {
                    a.rejected++;
                } else {
                    a.waiting++;
                }
            }
        }

        Map<String, MemberStats> out = new HashMap<>();
        for (User u : userRepository.findAll()) {
            if (u.getEmail() == null) continue;
            String email = lower(u.getEmail());
            Acc a = acc.getOrDefault(email, new Acc());

            a.trusted.sort(Comparator.comparing(TrustedReport::at, Comparator.nullsFirst(Comparator.naturalOrder())));
            List<List<String>> lists = new ArrayList<>();
            for (TrustedReport t : a.trusted) lists.add(t.confirmers());
            CredibilityRules.Credit credit = CredibilityRules.credit(lists, qualifies);

            int[] v = votes.getOrDefault(email, new int[3]);
            LocalDateTime reg = registered.get(email);
            int ageDays = reg == null ? 0 : (int) Math.max(0, Duration.between(reg, now).toDays());
            int commentsMade = commentsBy.getOrDefault(email, 0);
            int removed = removedBy.getOrDefault(email, 0);

            CredibilityRules.Result result = CredibilityRules.evaluate(new CredibilityRules.Evidence(
                credit.credited(), credit.discounted(), a.rejected, removed, a.suspicious, v[1], v[2], commentsMade, ageDays));

            out.put(email, new MemberStats(a.posts, a.first, a.merged, commentsMade,
                a.confirmations, a.upvotes, a.denials,
                credit.credited() + credit.discounted(), a.waiting, a.rejected,
                v[0], v[1], v[2], result));
        }
        return out;
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    private static boolean isReal(String email) {
        return !email.isBlank() && !email.startsWith("anonymous") && !email.equals("member");
    }
}