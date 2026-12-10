package com.locallens.backend.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.Comment;
import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.model.User;
import com.locallens.backend.model.UserBadge;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.repository.UserBadgeRepository;
import com.locallens.backend.repository.UserRepository;

@Service
public class RewardService {

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private PostVerificationRepository verificationRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserBadgeRepository badgeRepository;

    @Autowired
    private IncidentGrouper incidentGrouper;

    // everyone's numbers are counted from the database; reuse the result for 30 seconds
    private static final long CACHE_MS = 30_000L;
    private static final int LIST_LIMIT = 30;
    private volatile Snapshot cached;
    private volatile long cachedAt = 0;

    // ============================================================
    // ACHIEVEMENT BADGES (recognition only: badges do not give points)
    // ============================================================
    private record Achievement(String id, String emoji, String name, String description, int current, int target) {
        boolean earned() {
            return current >= target;
        }
    }

    private static List<Achievement> achievements(Stats s) {
        List<Achievement> list = new ArrayList<>();
        list.add(new Achievement("first_trusted", "✅", "First Trusted Report", "Get one of your reports confirmed by 3 neighbours", s.trustedReports, 1));
        list.add(new Achievement("reliable_source", "🎯", "Reliable Source", "Have 5 trusted reports", s.trustedReports, 5));
        list.add(new Achievement("authority", "🏛️", "Neighbourhood Authority", "Have 25 trusted reports", s.trustedReports, 25));
        list.add(new Achievement("photo_proof", "📸", "Photo Proof", "Have a trusted report with a verified photo", s.photoTrusted, 1));
        list.add(new Achievement("eyewitness", "🎥", "Eyewitness Pro", "Have 5 trusted reports with verified photos", s.photoTrusted, 5));
        list.add(new Achievement("first_responder", "🚨", "First Responder", "Have a trusted high-priority report", s.highTrusted, 1));
        list.add(new Achievement("emergency_hero", "🦸", "Emergency Hero", "Have 3 trusted high-priority reports", s.highTrusted, 3));
        list.add(new Achievement("fact_checker", "🔎", "Fact Checker", "Cast 5 votes that the community agreed with", s.correctVotes, 5));
        list.add(new Achievement("community_judge", "⚖️", "Community Judge", "Cast 25 votes that the community agreed with", s.correctVotes, 25));
        list.add(new Achievement("voice", "💬", "Voice of the Street", "Write 10 comments", s.commentsMade, 10));
        list.add(new Achievement("local_guide", "🧭", "Local Guide", "Have trusted reports in 3 different places", s.trustedAreas.size(), 3));
        list.add(new Achievement("clean_record", "💎", "Clean Record",
            "Be first to report 5 incidents, with none denied or flagged suspicious by the AI",
            (s.rejectedReports == 0 && s.suspicious == 0) ? s.firstReports : 0, 5));
        return list;
    }

    // ============================================================
    // EVERYTHING ONE PERSON HAS DONE, COUNTED FROM THE DATABASE
    // ============================================================
    private record LedgerEntry(LocalDateTime date, int points, String text) {
    }

    private static class Stats {
        int posts;
        int upvotesRaw;
        int firstReports;        // incidents this person reported FIRST
        int trustedReports;
        int rejectedReports;
        int duplicateReports;    // reports of an incident someone else reported first (earn nothing)
        int waitingReports;
        int photoTrusted;
        int highTrusted;
        int suspicious;
        int totalVotes;
        int correctVotes;
        int pendingVotes;
        int commentsMade;
        int rawPoints;

        Set<String> trustedAreas = new HashSet<>();
        List<LedgerEntry> ledger = new ArrayList<>();
        List<Map<String, Object>> reports = new ArrayList<>();

        void add(int points, LocalDateTime date, String text) {
            rawPoints += points;
            ledger.add(new LedgerEntry(date, points, text));
        }

        int points() {
            return Math.max(0, rawPoints);
        }
    }

    private record Ranked(User user, Stats stats, int points) {
    }

    private record Snapshot(Map<String, Stats> stats, Map<String, User> users, List<Ranked> ranking) {
    }

    // ============================================================
    // COUNTING (cached for 30 seconds)
    // ============================================================
    private Snapshot snapshot() {
        Snapshot s = cached;
        if (s != null && System.currentTimeMillis() - cachedAt < CACHE_MS) return s;

        synchronized (this) {
            s = cached;
            if (s != null && System.currentTimeMillis() - cachedAt < CACHE_MS) return s;
            s = buildSnapshot();
            cached = s;
            cachedAt = System.currentTimeMillis();
            return s;
        }
    }

    private Snapshot buildSnapshot() {
        List<Post> allPosts = postRepository.findAll();
        List<List<Post>> incidents = incidentGrouper.groupAll(allPosts);

        Map<Long, Integer> incidentOf = new HashMap<>();
        boolean[] trusted = new boolean[incidents.size()];
        boolean[] rejected = new boolean[incidents.size()];
        Map<String, Stats> map = new HashMap<>();

        // ---------- reports: who was FIRST, and did the community trust it? ----------
        for (int i = 0; i < incidents.size(); i++) {
            List<Post> group = incidents.get(i);

            int confirmed = 0;
            int denied = 0;
            for (Post p : group) {
                incidentOf.put(p.getId(), i);
                confirmed += p.getConfirmedCount();
                denied += p.getDeniedCount();
            }
            trusted[i] = ReputationRules.isTrusted(confirmed, denied);
            rejected[i] = ReputationRules.isRejected(confirmed, denied);

            for (int k = 0; k < group.size(); k++) {
                Post p = group.get(k);
                String email = p.getPostedBy();
                if (!isRealUser(email)) continue;

                Stats s = map.computeIfAbsent(email, x -> new Stats());
                s.posts++;
                s.upvotesRaw += p.getUpvotes() == null ? 0 : p.getUpvotes();

                if ("Suspicious".equals(p.getCredibility())) {
                    s.suspicious++;
                    s.add(ReputationRules.SUSPICIOUS_REPORT, p.getCreatedAt(),
                        "The AI found a report of yours suspicious: " + snippet(p.getContent()));
                }

                // not the first reporter: the same incident was already reported, so this earns nothing
                if (k > 0) {
                    s.duplicateReports++;
                    s.reports.add(report(p, "DUPLICATE",
                        "Someone reported this incident first, so this report earns nothing. Confirm the original report instead.",
                        0, confirmed, denied));
                    continue;
                }

                s.firstReports++;

                if (trusted[i]) {
                    s.trustedReports++;
                    s.trustedAreas.add(areaKey(p));

                    int earned = ReputationRules.TRUSTED_REPORT;
                    s.add(ReputationRules.TRUSTED_REPORT, p.getCreatedAt(),
                        "Your report was confirmed by " + confirmed + " neighbours: " + snippet(p.getContent()));

                    if (hasVerifiedPhoto(p)) {
                        s.photoTrusted++;
                        earned += ReputationRules.PHOTO_BONUS;
                        s.add(ReputationRules.PHOTO_BONUS, p.getCreatedAt(), "Verified photo bonus on: " + snippet(p.getContent()));
                    }
                    if ("High".equals(p.getSeverity())) {
                        s.highTrusted++;
                        earned += ReputationRules.HIGH_PRIORITY_BONUS;
                        s.add(ReputationRules.HIGH_PRIORITY_BONUS, p.getCreatedAt(), "High-priority bonus on: " + snippet(p.getContent()));
                    }
                    s.reports.add(report(p, "TRUSTED", "Confirmed by " + confirmed + " neighbours", earned, confirmed, denied));

                } else if (rejected[i]) {
                    s.rejectedReports++;
                    s.add(ReputationRules.REJECTED_REPORT, p.getCreatedAt(),
                        "The community denied your report: " + snippet(p.getContent()));
                    s.reports.add(report(p, "REJECTED", "Denied by " + denied + " neighbours",
                        ReputationRules.REJECTED_REPORT, confirmed, denied));

                } else {
                    s.waitingReports++;
                    s.reports.add(report(p, "WAITING",
                        confirmed + " of " + ReputationRules.CONFIRMATIONS_TO_TRUST
                            + " confirmations. Share it so neighbours can confirm it.",
                        0, confirmed, denied));
                }
            }
        }

        // ---------- votes: paid only when the community agrees with you ----------
        for (PostVerification v : verificationRepository.findAll()) {
            boolean confirm = "confirm".equals(v.getAction());
            boolean deny = "deny".equals(v.getAction());
            if (!confirm && !deny) continue;
            if (!isRealUser(v.getUserEmail())) continue;

            Integer idx = incidentOf.get(v.getPostId());
            if (idx == null) continue;   // the report was deleted

            Stats s = map.computeIfAbsent(v.getUserEmail(), x -> new Stats());
            s.totalVotes++;

            boolean resolved = trusted[idx] || rejected[idx];
            if (!resolved) {
                s.pendingVotes++;
                continue;
            }

            boolean correct = (trusted[idx] && confirm) || (rejected[idx] && deny);
            if (correct) {
                s.correctVotes++;
                s.add(ReputationRules.CORRECT_VOTE, null,
                    "You " + (confirm ? "confirmed" : "denied") + " a report and the community agreed: "
                        + snippet(incidents.get(idx).get(0).getContent()));
            }
        }

        // ---------- comments: 1 point each, at most 5 points a day ----------
        Map<String, Map<LocalDate, Integer>> commentDays = new HashMap<>();
        for (Comment c : commentRepository.findAll()) {
            if (!isRealUser(c.getCommentedBy())) continue;

            Stats s = map.computeIfAbsent(c.getCommentedBy(), x -> new Stats());
            s.commentsMade++;

            Object when = c.getCreatedAt();
            if (when instanceof LocalDateTime t) {
                commentDays.computeIfAbsent(c.getCommentedBy(), x -> new HashMap<>()).merge(t.toLocalDate(), 1, Integer::sum);
            }
        }
        for (Map.Entry<String, Map<LocalDate, Integer>> e : commentDays.entrySet()) {
            Stats s = map.get(e.getKey());
            for (Map.Entry<LocalDate, Integer> day : e.getValue().entrySet()) {
                int points = Math.min(day.getValue() * ReputationRules.PER_COMMENT, ReputationRules.MAX_COMMENT_POINTS_PER_DAY);
                s.add(points, day.getKey().atStartOfDay(), "Comments you wrote on " + day.getKey());
            }
        }

        // ---------- everyone, ranked ----------
        Map<String, User> users = new HashMap<>();
        List<Ranked> ranking = new ArrayList<>();
        for (User u : userRepository.findAll()) {
            if (u.getEmail() == null) continue;
            users.put(u.getEmail(), u);
            Stats s = map.getOrDefault(u.getEmail(), new Stats());
            ranking.add(new Ranked(u, s, s.points()));
        }

        ranking.sort((a, b) -> {
            int c = Integer.compare(b.points(), a.points());
            return c != 0 ? c : Integer.compare(b.stats().posts, a.stats().posts);
        });

        return new Snapshot(map, users, ranking);
    }

    private Map<String, Object> report(Post p, String status, String detail, int points, int confirmed, int denied) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", p.getId());
        m.put("text", p.getContent());
        m.put("area", p.getArea() == null ? "" : p.getArea().split(",")[0].trim());
        m.put("category", p.getCategory());
        m.put("createdAt", p.getCreatedAt());
        m.put("status", status);
        m.put("detail", detail);
        m.put("points", points);
        m.put("confirmations", confirmed);
        m.put("denials", denied);
        m.put("needed", ReputationRules.CONFIRMATIONS_TO_TRUST);
        return m;
    }

    private boolean hasVerifiedPhoto(Post p) {
        return "Verified".equals(p.getImageVerdict()) || "Likely Real".equals(p.getImageVerdict());
    }

    private String areaKey(Post p) {
        return p.getArea() == null ? "" : p.getArea().split(",")[0].trim().toLowerCase();
    }

    private static String snippet(String text) {
        if (text == null) return "";
        String t = text.length() > 60 ? text.substring(0, 60) + "..." : text;
        return "\"" + t + "\"";
    }

    private static int newestFirst(LocalDateTime a, LocalDateTime b) {
        if (a == null && b == null) return 0;
        if (a == null) return 1;
        if (b == null) return -1;
        return b.compareTo(a);
    }

    private boolean isRealUser(String email) {
        return email != null && !email.isBlank() && !email.startsWith("anonymous");
    }

    private List<String> topEmojis(Stats s, int max) {
        List<String> earned = new ArrayList<>();
        for (Achievement a : achievements(s)) {
            if (a.earned()) earned.add(a.emoji());
        }
        return earned.size() <= max ? earned : new ArrayList<>(earned.subList(earned.size() - max, earned.size()));
    }

    // ============================================================
    // 1-based level of a person (used by the perks in other services)
    // ============================================================
    public int levelOf(String email) {
        if (!isRealUser(email)) return 1;
        Stats s = snapshot().stats().get(email);
        return s == null ? 1 : ReputationRules.levelIndex(s.points()) + 1;
    }

    // ============================================================
    // ONE MEMBER: points, level, my reports, ledger, badges, perks
    // ============================================================
    public Map<String, Object> myStats(String email) {
        List<Ranked> ranking = snapshot().ranking();

        int rank = ranking.size() + 1;
        Stats stats = new Stats();
        int points = 0;
        for (int i = 0; i < ranking.size(); i++) {
            if (email.equals(ranking.get(i).user().getEmail())) {
                rank = i + 1;
                stats = ranking.get(i).stats();
                points = ranking.get(i).points();
                break;
            }
        }

        int lvl = ReputationRules.levelIndex(points);
        boolean top = lvl == ReputationRules.LEVEL_POINTS.length - 1;
        int floor = ReputationRules.LEVEL_POINTS[lvl];
        int ceiling = top ? floor : ReputationRules.LEVEL_POINTS[lvl + 1];
        int progress = top ? 100 : (int) Math.round(100.0 * (points - floor) / (ceiling - floor));

        // remember when each badge was first earned, and detect the ones earned just now
        List<Achievement> list = achievements(stats);
        Map<String, LocalDateTime> earnedAt = new HashMap<>();
        for (UserBadge b : badgeRepository.findByUserEmail(email)) earnedAt.put(b.getBadgeId(), b.getEarnedAt());

        List<String> newlyEarned = new ArrayList<>();
        for (Achievement a : list) {
            if (a.earned() && !earnedAt.containsKey(a.id())) {
                try {
                    UserBadge ub = new UserBadge();
                    ub.setUserEmail(email);
                    ub.setBadgeId(a.id());
                    badgeRepository.save(ub);
                    earnedAt.put(a.id(), ub.getEarnedAt());
                    newlyEarned.add(a.id());
                } catch (Exception ignored) {
                    // already saved by a parallel request
                }
            }
        }

        List<Map<String, Object>> achievementsOut = new ArrayList<>();
        int earnedCount = 0;
        for (Achievement a : list) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", a.id());
            m.put("emoji", a.emoji());
            m.put("name", a.name());
            m.put("description", a.description());
            m.put("current", Math.min(a.current(), a.target()));
            m.put("target", a.target());
            m.put("earned", a.earned());
            m.put("earnedAt", a.earned() ? earnedAt.get(a.id()) : null);
            if (a.earned()) earnedCount++;
            achievementsOut.add(m);
        }

        List<Map<String, Object>> perks = ReputationRules.perks();
        for (Map<String, Object> perk : perks) {
            perk.put("unlocked", (lvl + 1) >= ((Number) perk.get("level")).intValue());
        }

        // my reports, newest first
        List<Map<String, Object>> reports = new ArrayList<>(stats.reports);
        reports.sort((a, b) -> newestFirst((LocalDateTime) a.get("createdAt"), (LocalDateTime) b.get("createdAt")));

        // my ledger: every reward and penalty with its reason, newest first
        List<LedgerEntry> entries = new ArrayList<>(stats.ledger);
        entries.sort((a, b) -> newestFirst(a.date(), b.date()));
        List<Map<String, Object>> ledger = new ArrayList<>();
        for (LedgerEntry e : entries) {
            if (e.points() == 0) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("points", e.points());
            m.put("text", e.text());
            m.put("date", e.date());
            ledger.add(m);
            if (ledger.size() >= LIST_LIMIT) break;
        }

        Map<String, Object> summary = new HashMap<>();
        summary.put("firstReports", stats.firstReports);
        summary.put("trustedReports", stats.trustedReports);
        summary.put("waitingReports", stats.waitingReports);
        summary.put("duplicateReports", stats.duplicateReports);
        summary.put("rejectedReports", stats.rejectedReports);
        summary.put("correctVotes", stats.correctVotes);
        summary.put("pendingVotes", stats.pendingVotes);
        summary.put("commentsMade", stats.commentsMade);

        Map<String, Object> r = new HashMap<>();
        r.put("score", points);                 // older screens read "score"
        r.put("points", points);
        r.put("badge", ReputationRules.LEVEL_BADGES[lvl]);
        r.put("level", lvl + 1);
        r.put("nextBadge", top ? null : ReputationRules.LEVEL_BADGES[lvl + 1]);
        r.put("pointsToNext", top ? 0 : ceiling - points);
        r.put("progressPercent", progress);
        r.put("rank", rank);
        r.put("totalUsers", ranking.size());
        r.put("totalPosts", stats.posts);       // older screens
        r.put("totalUpvotes", stats.upvotesRaw);
        r.put("summary", summary);
        r.put("reports", reports.size() > LIST_LIMIT ? new ArrayList<>(reports.subList(0, LIST_LIMIT)) : reports);
        r.put("ledger", ledger);
        r.put("achievements", achievementsOut);
        r.put("earnedCount", earnedCount);
        r.put("totalAchievements", list.size());
        r.put("newlyEarned", newlyEarned);
        r.put("perks", perks);
        r.put("rules", rules());
        r.put("notes", notes());
        return r;
    }

    // ============================================================
    // LEADERBOARD (optionally for one city)
    // ============================================================
    public Map<String, Object> leaderboard(String city, int limit, String viewerEmail) {
        int max = Math.min(Math.max(limit, 1), 20);
        String key = city == null ? "" : city.trim().toLowerCase();

        List<Map<String, Object>> entries = new ArrayList<>();
        int rank = 0;

        for (Ranked r : snapshot().ranking()) {
            if (r.points() <= 0) continue;   // only people who actually earned something

            String userCity = r.user().getCity() == null ? "" : r.user().getCity();
            if (!key.isEmpty() && !userCity.toLowerCase().contains(key)) continue;

            rank++;
            if (entries.size() >= max) break;

            Map<String, Object> e = new HashMap<>();
            e.put("rank", rank);
            e.put("name", r.user().getName());
            e.put("city", userCity);
            e.put("points", r.points());
            e.put("badge", ReputationRules.LEVEL_BADGES[ReputationRules.levelIndex(r.points())]);
            e.put("badges", topEmojis(r.stats(), 3));
            e.put("trustedReports", r.stats().trustedReports);
            e.put("reports", r.stats().posts);
            e.put("you", viewerEmail != null && viewerEmail.equals(r.user().getEmail()));
            entries.add(e);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("entries", entries);
        response.put("rules", rules());
        response.put("notes", notes());
        response.put("badges", levelLadder());
        response.put("achievements", achievementCatalog());
        response.put("perks", ReputationRules.perks());
        return response;
    }

    // ============================================================
    // NAMES AND BADGES NEXT TO REPORTERS IN THE FEED
    // ============================================================
    public List<Map<String, Object>> withReporterInfo(List<Map<String, Object>> cards) {
        Snapshot snap = snapshot();

        for (Map<String, Object> card : cards) {
            List<Map<String, Object>> info = new ArrayList<>();

            if (card.get("reportedBy") instanceof List<?> reporters) {
                for (Object o : reporters) {
                    String email = o == null ? "" : o.toString();
                    Map<String, Object> m = new HashMap<>();

                    if (!isRealUser(email)) {
                        m.put("name", "Anonymous");
                        m.put("level", 0);
                        m.put("badge", null);
                        m.put("badges", new ArrayList<String>());
                    } else {
                        User u = snap.users().get(email);
                        Stats s = snap.stats().get(email);
                        int lvl = ReputationRules.levelIndex(s == null ? 0 : s.points());

                        m.put("name", u == null ? "Member" : u.getName());
                        m.put("level", lvl + 1);
                        m.put("badge", ReputationRules.LEVEL_BADGES[lvl]);
                        m.put("badges", s == null ? new ArrayList<String>() : topEmojis(s, 3));
                    }
                    info.add(m);
                }
            }
            card.put("reporterInfo", info);
        }
        return cards;
    }

    // ============================================================
    // DESCRIPTIONS FOR THE SCREENS
    // ============================================================
    private List<Map<String, Object>> rules() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(rule("Your report is the FIRST of its incident and " + ReputationRules.CONFIRMATIONS_TO_TRUST
            + " or more neighbours confirm it (more confirm than deny)", ReputationRules.TRUSTED_REPORT));
        list.add(rule("...and it has a verified photo", ReputationRules.PHOTO_BONUS));
        list.add(rule("...and it is a high-priority incident", ReputationRules.HIGH_PRIORITY_BONUS));
        list.add(rule("You confirm or deny a report and the community agrees with you", ReputationRules.CORRECT_VOTE));
        list.add(rule("Each comment you write (up to " + ReputationRules.MAX_COMMENT_POINTS_PER_DAY + " points a day)", ReputationRules.PER_COMMENT));
        list.add(rule("The community denies your report", ReputationRules.REJECTED_REPORT));
        list.add(rule("The AI finds your report suspicious", ReputationRules.SUSPICIOUS_REPORT));
        return list;
    }

    private List<String> notes() {
        List<String> list = new ArrayList<>();
        list.add("Posting alone earns nothing. Points come when other people confirm your report.");
        list.add("Only the first report of an incident can earn points. Later reports of the same incident earn nothing, so confirm the existing report instead.");
        list.add("Votes earn points only when the community agrees with you, so verify carefully.");
        list.add("Points are virtual. They unlock levels, badges and perks, and cannot be exchanged for cash.");
        return list;
    }

    private Map<String, Object> rule(String label, int points) {
        Map<String, Object> m = new HashMap<>();
        m.put("label", label);
        m.put("points", points);
        return m;
    }

    private List<Map<String, Object>> levelLadder() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < ReputationRules.LEVEL_BADGES.length; i++) {
            Map<String, Object> m = new HashMap<>();
            m.put("name", ReputationRules.LEVEL_BADGES[i]);
            m.put("from", ReputationRules.LEVEL_POINTS[i]);
            list.add(m);
        }
        return list;
    }

    private List<Map<String, Object>> achievementCatalog() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Achievement a : achievements(new Stats())) {
            Map<String, Object> m = new HashMap<>();
            m.put("emoji", a.emoji());
            m.put("name", a.name());
            m.put("description", a.description());
            list.add(m);
        }
        return list;
    }
}