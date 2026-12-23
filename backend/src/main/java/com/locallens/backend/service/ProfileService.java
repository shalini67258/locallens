package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.User;
import com.locallens.backend.model.UserProfile;
import com.locallens.backend.repository.UserProfileRepository;
import com.locallens.backend.repository.UserRepository;

// Builds the PUBLIC profile. It never contains an email address, a city or any private detail.
@Service
public class ProfileService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository profileRepository;

    @Autowired
    private CredibilityService credibilityService;

    @Autowired
    private RewardService rewardService;

    @Autowired
    private AvatarService avatarService;

    private final Set<String> known = ConcurrentHashMap.newKeySet();

    // makes sure a member has a profile row; the first moment we see an account is recorded as its registration date
    public void ensure(String emailRaw) {
        String email = lower(emailRaw);
        if (email.isEmpty() || known.contains(email)) return;
        if (!profileRepository.existsById(email)) {
            UserProfile p = new UserProfile();
            p.setEmail(email);
            p.setRegisteredAt(LocalDateTime.now());
            p.setUpdatedAt(LocalDateTime.now());
            try {
                profileRepository.save(p);
            } catch (Exception ignored) {
                // another request created it first
            }
        }
        known.add(email);
    }

    public Map<String, Object> publicProfile(String memberId, String viewerEmail) {
        User user = findByMemberId(memberId);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This member's profile is not available.");
        }
        String email = lower(user.getEmail());
        UserProfile profile = profileRepository.findById(email).orElse(null);
        CredibilityService.MemberStats s = credibilityService.of(email);
        boolean me = viewerEmail != null && lower(viewerEmail).equals(email);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("memberId", memberId);
        m.put("name", displayName(user, profile));
        m.put("isMe", me);

        boolean hasPicture = avatarService.exists(memberId);
        m.put("hasPicture", hasPicture);
        if (hasPicture) m.put("pictureUrl", "/api/profile/picture/" + memberId + "?v=" + avatarService.version(memberId));

        m.put("batch", batchLabel(profile));
        m.put("memberSince", profile == null ? null : profile.getRegisteredAt());
        m.put("emailVerified", true);
        m.put("verification", "Email verified: this member confirmed a code sent to their inbox.");

        try {
            Map<String, Object> rewards = rewardService.myStats(email);
            m.put("level", rewards.get("badge"));
            List<Map<String, Object>> earned = new ArrayList<>();
            if (rewards.get("achievements") instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> a && Boolean.TRUE.equals(a.get("earned"))) {
                        Map<String, Object> b = new LinkedHashMap<>();
                        b.put("emoji", a.get("emoji"));
                        b.put("name", a.get("name"));
                        b.put("description", a.get("description"));
                        earned.add(b);
                    }
                }
            }
            m.put("badges", earned);
            m.put("totalBadges", rewards.get("totalAchievements"));
        } catch (Exception e) {
            m.put("badges", new ArrayList<>());
        }

        Map<String, Object> votes = new LinkedHashMap<>();
        votes.put("total", s.confirmationsReceived() + s.upvotesReceived());
        votes.put("confirmations", s.confirmationsReceived());
        votes.put("upvotes", s.upvotesReceived());
        votes.put("denials", s.denialsReceived());

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("posts", s.posts());
        stats.put("firstReports", s.firstReports());
        stats.put("mergedReports", s.mergedReports());
        stats.put("comments", s.comments());
        stats.put("votesReceived", votes);
        stats.put("trustedReports", s.trustedReports());
        stats.put("waitingReports", s.waitingReports());
        stats.put("votesCast", s.votesCast());
        m.put("stats", stats);

        CredibilityRules.Result r = s.credibility();
        List<Map<String, Object>> parts = new ArrayList<>();
        for (CredibilityRules.Part p : r.parts()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("label", p.label());
            pm.put("points", p.points());
            pm.put("explanation", p.explanation());
            parts.add(pm);
        }
        Map<String, Object> cred = new LinkedHashMap<>();
        cred.put("score", r.score());
        cred.put("label", r.label());
        cred.put("tone", r.tone());
        cred.put("summary", r.summary());
        cred.put("evidenceUnits", r.evidenceUnits());
        cred.put("neededUnits", r.neededUnits());
        cred.put("base", r.base());
        cred.put("parts", parts);
        cred.put("rules", CredibilityRules.rules());
        m.put("credibility", cred);

        m.put("updatedAt", LocalDateTime.now());

        if (me) {
            Map<String, Object> settings = new LinkedHashMap<>();
            settings.put("batchYear", profile == null ? null : profile.getBatchYear());
            settings.put("showBatch", profile == null || profile.isShowBatch());
            settings.put("showFullName", profile != null && profile.isShowFullName());
            m.put("settings", settings);
        }
        return m;
    }

    public Map<String, Object> updateSettings(String emailRaw, Object batchYear, Boolean showBatch, Boolean showFullName) {
        String email = lower(emailRaw);
        ensure(email);
        UserProfile p = profileRepository.findById(email).orElseGet(() -> {
            UserProfile created = new UserProfile();
            created.setEmail(email);
            created.setRegisteredAt(LocalDateTime.now());
            return created;
        });

        Integer year = null;
        String text = batchYear == null ? "" : String.valueOf(batchYear).trim();
        if (!text.isEmpty()) {
            try {
                year = Integer.valueOf(text);
            } catch (NumberFormatException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the batch as a year, for example 2027.");
            }
            int max = Year.now().getValue() + 8;
            if (year < 1950 || year > max) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a batch year between 1950 and " + max + ".");
            }
        }
        p.setBatchYear(year);
        if (showBatch != null) p.setShowBatch(showBatch);
        if (showFullName != null) p.setShowFullName(showFullName);
        p.setUpdatedAt(LocalDateTime.now());
        profileRepository.save(p);

        return publicProfile(MemberId.of(email), email);
    }

    public User findByMemberId(String memberId) {
        if (memberId == null || memberId.isBlank()) return null;
        for (User u : userRepository.findAll()) {
            if (u.getEmail() != null && MemberId.of(u.getEmail()).equals(memberId)) return u;
        }
        return null;
    }

    // "Shalini Aligeti" -> "Shalini A." unless the member chose to show their full name
    private String displayName(User user, UserProfile profile) {
        String name = user.getName() == null ? "" : user.getName().trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) return "Member";
        if (profile != null && profile.isShowFullName()) return name;
        String[] parts = name.split(" ");
        if (parts.length == 1) return parts[0];
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    private String batchLabel(UserProfile profile) {
        if (profile == null || profile.getBatchYear() == null || !profile.isShowBatch()) return null;
        return "Batch of " + profile.getBatchYear();
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }
}