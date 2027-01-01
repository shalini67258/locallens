package com.locallens.backend.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.ArrivalNotice;
import com.locallens.backend.model.User;
import com.locallens.backend.model.UserProfile;
import com.locallens.backend.repository.ArrivalNoticeRepository;
import com.locallens.backend.repository.UserProfileRepository;
import com.locallens.backend.repository.UserRepository;

// "Welcome to Tirupati": an emailed summary when a member's GPS puts them in a new city.
// It is sent at most once per city per 12 hours and 4 a day. Only the city is remembered, never a position.
@Service
public class NearbyService {

    private static final int SAME_CITY_HOURS = 12;
    private static final int MAX_PER_DAY = 4;

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository profileRepository;

    @Autowired
    private ArrivalNoticeRepository noticeRepository;

    @Autowired
    private EmailChannel emailChannel;

    @Autowired
    private ProfileService profileService;

    @Value("${app.frontend-url:https://locallens-nccs.onrender.com}")
    private String frontendUrl;

    public Map<String, Object> arrival(String emailRaw, double lat, double lng, String cityRaw, String labelRaw, int radiusKm) {
        String email = emailRaw == null ? "" : emailRaw.trim().toLowerCase();
        String city = GeoUtil.cleanLabel(cityRaw);
        String label = GeoUtil.cleanLabel(labelRaw);

        if (city.length() < 2) throw bad("Which city are you in?");
        if (!GeoUtil.validPoint(lat, lng)) throw bad("That position is not valid.");
        if (!GeoUtil.RADII.contains(radiusKm)) throw bad("Choose 5, 10, 15 or 25 km.");

        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in."));

        profileService.ensure(email);
        UserProfile profile = profileRepository.findById(email).orElse(null);
        if (profile != null && !profile.wantsArrivalEmails()) return answer(false, "Arrival emails are switched off.");

        String cityKey = city.toLowerCase();
        String home = user.getCity() == null ? "" : user.getCity().trim().toLowerCase();
        if (!home.isEmpty() && (home.contains(cityKey) || cityKey.contains(home))) return answer(false, "This is your home city.");

        LocalDateTime now = LocalDateTime.now();
        if (noticeRepository.existsByUserEmailAndCityKeyAndSentAtAfter(email, cityKey, now.minusHours(SAME_CITY_HOURS))) {
            return answer(false, "A summary for this city was already emailed recently.");
        }
        if (noticeRepository.countByUserEmailAndSentAtAfter(email, now.minusHours(24)) >= MAX_PER_DAY) {
            return answer(false, "The daily limit of arrival emails was reached.");
        }

        Map<String, Object> summary = summaryService.summarizeNear(lat, lng, radiusKm, label.isEmpty() ? city : label, city);

        ArrivalNotice notice = new ArrivalNotice();
        notice.setUserEmail(email);
        notice.setCityKey(cityKey);
        noticeRepository.save(notice);

        Long noticeId = notice.getId();
        String subject = "LocalLens: what is happening near you in " + city;
        String text = body(user, city, radiusKm, summary);
        CompletableFuture.runAsync(() -> {
            if (!emailChannel.send(email, subject, text)) noticeRepository.deleteById(noticeId);   // failed: allow a retry
        });

        return answer(true, "We emailed you a summary.");
    }

    public Map<String, Object> preferences(String emailRaw) {
        String email = emailRaw.trim().toLowerCase();
        profileService.ensure(email);
        UserProfile p = profileRepository.findById(email).orElse(null);
        Map<String, Object> m = new HashMap<>();
        m.put("arrivalEmails", p == null || p.wantsArrivalEmails());
        return m;
    }

    public Map<String, Object> setPreferences(String emailRaw, boolean on) {
        String email = emailRaw.trim().toLowerCase();
        profileService.ensure(email);
        UserProfile p = profileRepository.findById(email).orElseGet(() -> {
            UserProfile created = new UserProfile();
            created.setEmail(email);
            created.setRegisteredAt(LocalDateTime.now());
            return created;
        });
        p.setArrivalEmails(on);
        p.setUpdatedAt(LocalDateTime.now());
        profileRepository.save(p);
        return preferences(email);
    }

    private String body(User user, String city, int radiusKm, Map<String, Object> s) {
        String base = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;

        StringBuilder sb = new StringBuilder();
        sb.append("Hi ").append(user.getName()).append(",\n\n");
        sb.append("Welcome to ").append(city).append(". Here is what neighbours have reported within ")
            .append(radiusKm).append(" km of you:\n\n");
        sb.append(String.valueOf(s.get("summary")).replaceAll("\\s*\\[\\d{1,2}\\]", "")).append("\n\n");

        if (s.get("highlights") instanceof List<?> items && !items.isEmpty()) {
            sb.append("Most important reports:\n");
            int shown = 0;
            for (Object o : items) {
                if (shown++ >= 3) break;
                if (o instanceof Map<?, ?> m) {
                    sb.append(" - ").append(m.get("category")).append(" in ").append(m.get("locality"))
                        .append(": ").append(m.get("content")).append(" (").append(m.get("verdict")).append(")\n");
                }
            }
            sb.append("\n");
        }

        sb.append("These are community reports, not official confirmations. In an emergency, call 112.\n\n");
        sb.append("See everything near you: ").append(base).append("/feed\n\n");
        sb.append("Your position was never saved. You get this when you arrive in a new city. ")
            .append("You can switch it off any time in the live-location card on the LocalLens home page.\n");
        return sb.toString();
    }

    private Map<String, Object> answer(boolean sent, String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("sent", sent);
        m.put("message", message);
        return m;
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}