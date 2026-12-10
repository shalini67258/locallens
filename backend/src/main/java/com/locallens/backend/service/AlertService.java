package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.locallens.backend.model.AlertLog;
import com.locallens.backend.model.AlertPreference;
import com.locallens.backend.model.Post;
import com.locallens.backend.model.User;
import com.locallens.backend.repository.AlertLogRepository;
import com.locallens.backend.repository.AlertPreferenceRepository;
import com.locallens.backend.repository.UserRepository;

import jakarta.annotation.PreDestroy;

@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AlertPreferenceRepository preferenceRepository;

    @Autowired
    private AlertLogRepository logRepository;

    @Autowired
    private EmailChannel emailChannel;

    @Autowired
    private RewardService rewardService;

    @Value("${app.frontend-url:https://locallens-nccs.onrender.com}")
    private String frontendUrl;

    // ---------- the policy ----------
    public static final int MAX_ALERTS_PER_USER_PER_DAY = 5;
    public static final int MAX_BROADCASTS_PER_REPORTER_PER_DAY = 3;   // Trusted Reporters get double (a reward)
    public static final int DEDUPE_HOURS = 6;

    // ONE worker: alert broadcasts run one after another, so nobody receives two emails for the same incident.
    // Sending happens off the request thread, so posting a report never waits for emails.
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    // called once, right after a report is saved
    public void onNewReport(Post post) {
        String reason = notAlertWorthyReason(post);
        if (reason != null) {
            log.info("ALERT skipped for report {}: {}", post.getId(), reason);
            return;
        }

        executor.submit(() -> {
            try {
                broadcast(post);
            } catch (Exception e) {
                log.error("ALERT broadcast failed for report {}", post.getId(), e);
            }
        });
    }

    // only reports that are serious AND look genuine AND come from an account
    private String notAlertWorthyReason(Post post) {
        String reporter = post.getPostedBy();
        if (reporter == null || reporter.isBlank() || reporter.startsWith("anonymous")) {
            return "anonymous reporter";
        }
        if (!"High".equals(post.getSeverity())) {
            return "severity is " + post.getSeverity();
        }
        if (!"Likely Real".equals(post.getCredibility())) {
            return "AI credibility is " + post.getCredibility();
        }
        return null;
    }

    private void broadcast(Post post) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime dayAgo = now.minusHours(24);

        // Trusted Reporters (level 5 and above) may trigger twice as many broadcasts a day
        int broadcastLimit = rewardService.levelOf(post.getPostedBy()) >= ReputationRules.TRUSTED_LEVEL
            ? MAX_BROADCASTS_PER_REPORTER_PER_DAY * 2
            : MAX_BROADCASTS_PER_REPORTER_PER_DAY;

        if (logRepository.countBroadcastsByReporter(post.getPostedBy(), dayAgo) >= broadcastLimit) {
            log.info("ALERT skipped for report {}: reporter reached the daily broadcast limit", post.getId());
            return;
        }

        String area = post.getArea() == null ? "" : post.getArea();
        String areaText = area.toLowerCase();
        String areaLabel = area.split(",")[0].trim();
        String areaKey = areaLabel.toLowerCase();

        int sent = 0;

        for (User user : userRepository.findAll()) {
            String email = user.getEmail();
            String city = user.getCity();

            if (email == null || city == null || city.isBlank()) continue;
            if (email.equals(post.getPostedBy())) continue;                       // not to the reporter
            if (!areaText.contains(city.trim().toLowerCase())) continue;          // not their city
            if (!alertsEnabled(email)) continue;                                  // they opted out
            if (logRepository.countByRecipientEmailAndSentAtAfter(email, dayAgo) >= MAX_ALERTS_PER_USER_PER_DAY) continue;
            if (logRepository.existsByRecipientEmailAndCategoryAndAreaKeyAndSentAtAfter(
                    email, post.getCategory(), areaKey, now.minusHours(DEDUPE_HOURS))) continue;

            boolean delivered = emailChannel.send(email, subject(post, areaLabel), body(user, post, areaLabel));
            if (!delivered) continue;

            AlertLog entry = new AlertLog();
            entry.setRecipientEmail(email);
            entry.setReporterEmail(post.getPostedBy());
            entry.setPostId(post.getId());
            entry.setCategory(post.getCategory());
            entry.setAreaKey(areaKey);
            entry.setAreaLabel(areaLabel);
            entry.setChannel(emailChannel.name());
            logRepository.save(entry);
            sent++;
        }

        log.info("ALERT report {}: {} person(s) alerted in {}", post.getId(), sent, areaLabel);
    }

    private boolean alertsEnabled(String email) {
        return preferenceRepository.findById(email).map(AlertPreference::isEnabled).orElse(true);
    }

    private String subject(Post post, String areaLabel) {
        return "🚨 LocalLens: High-priority " + post.getCategory() + " in " + areaLabel;
    }

    private String body(User user, Post post, String areaLabel) {
        String base = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;

        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(user.getName()).append(",\n\n");
        sb.append("A high-priority report was just posted in ").append(areaLabel).append(":\n\n");
        sb.append(post.getEmoji() == null ? "" : post.getEmoji() + " ").append(post.getCategory()).append("\n");
        sb.append("\"").append(post.getContent()).append("\"\n\n");
        sb.append("Severity: High\n");
        sb.append("AI check: reads like a genuine report\n");
        sb.append("Status: just reported, not yet confirmed by neighbours\n\n");
        sb.append("This is a community report, not an official confirmation.\n");
        sb.append("If anyone is in danger, call 112.\n\n");
        sb.append("See it and confirm or deny it: ").append(base).append("/feed\n\n");
        sb.append("You are getting this because alerts are on for ").append(user.getCity()).append(".\n");
        sb.append("You can turn them off any time in your profile: ").append(base).append("/profile\n");
        return sb.toString();
    }
}