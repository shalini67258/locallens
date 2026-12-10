package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.locallens.backend.model.Post;
import com.locallens.backend.model.PostVerification;
import com.locallens.backend.model.User;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.PostRepository;
import com.locallens.backend.repository.PostVerificationRepository;
import com.locallens.backend.repository.UserBadgeRepository;
import com.locallens.backend.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RewardServiceTest {

    @Mock
    private PostRepository postRepository;

    @Mock
    private PostVerificationRepository verificationRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserBadgeRepository badgeRepository;

    @InjectMocks
    private RewardService service;

    private User user(String name) {
        User u = new User();
        u.setName(name);
        u.setEmail(name.toLowerCase() + "@x.com");
        u.setCity("Hyderabad");
        return u;
    }

    private Post post(long id, String by, String area, String category, String text, LocalDateTime at,
                      int confirmed, int denied) {
        Post p = new Post();
        p.setId(id);
        p.setPostedBy(by + "@x.com");
        p.setArea(area);
        p.setCategory(category);
        p.setContent(text);
        p.setCreatedAt(at);
        p.setConfirmedCount(confirmed);
        p.setDeniedCount(denied);
        p.setCredibility("Likely Real");
        p.setSeverity("Medium");
        return p;
    }

    private PostVerification vote(long postId, String by, String action) {
        PostVerification v = new PostVerification();
        v.setPostId(postId);
        v.setUserEmail(by + "@x.com");
        v.setAction(action);
        return v;
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "incidentGrouper",
            new IncidentGrouper(new SimilarityService(), new IncidentPolicy()));

        LocalDateTime sept5 = LocalDateTime.of(2026, 9, 5, 8, 10);

        // incident 1: A reported first, C reported the same thing 30 minutes later (a duplicate); 3 people confirmed
        Post p1 = post(1, "a", "Kukatpally", "Power Cut", "Power cut since morning", sept5, 3, 0);
        p1.setImageVerdict("Verified");
        Post p2 = post(2, "c", "Kukatpally", "Power Cut", "No current since morning", sept5.plusMinutes(30), 0, 0);

        // incident 2: D reported a fire; only 1 confirmation so far (still waiting)
        Post p3 = post(3, "d", "Kukatpally", "Emergency", "Building fire reported residents please evacuate", sept5.plusHours(9), 1, 0);
        p3.setSeverity("High");

        // incident 3: E reported a pothole and 3 people denied it
        Post p4 = post(4, "e", "Kondapur", "Road Issue", "Big pothole on main road", sept5.minusDays(4), 0, 3);
        p4.setPersistence("Ongoing");

        // incident 4: A reports the same words a month later (a new, separate incident, still waiting)
        Post p5 = post(5, "a", "Kukatpally", "Power Cut", "Power cut since morning", sept5.plusDays(30), 0, 0);

        when(postRepository.findAll()).thenReturn(List.of(p1, p2, p3, p4, p5));

        when(verificationRepository.findAll()).thenReturn(List.of(
            vote(1, "b", "confirm"), vote(1, "d", "confirm"), vote(1, "e", "confirm"),
            vote(4, "b", "deny"), vote(4, "d", "deny"), vote(4, "f", "deny"),
            vote(3, "f", "confirm")));

        when(commentRepository.findAll()).thenReturn(List.of());
        when(userRepository.findAll()).thenReturn(
            List.of(user("A"), user("B"), user("C"), user("D"), user("E"), user("F")));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Integer> pointsByName() {
        Map<String, Object> board = service.leaderboard(null, 20, null);
        Map<String, Integer> points = new HashMap<>();
        for (Map<String, Object> entry : (List<Map<String, Object>>) board.get("entries")) {
            points.put((String) entry.get("name"), (Integer) entry.get("points"));
        }
        return points;
    }

    @Test
    void onlyTheTrustedFirstReportIsPaid() {
        Map<String, Integer> points = pointsByName();
        assertEquals(25, points.get("A"));   // trusted report 20 + verified photo 5
        assertEquals(4, points.get("B"));    // two votes the community agreed with
        assertEquals(4, points.get("D"));    // two votes the community agreed with
        assertEquals(2, points.get("F"));    // one correct vote (the vote on the waiting report is not paid yet)
    }

    @Test
    void duplicatesAndRejectedReportsEarnNothing() {
        Map<String, Integer> points = pointsByName();
        assertTrue(!points.containsKey("C"), "C only posted a duplicate and must earn nothing");
        assertTrue(!points.containsKey("E"), "E's report was denied (-10) so E must not be on the board");
    }

    @Test
    @SuppressWarnings("unchecked")
    void myReportsShowTheirStatus() {
        Map<String, Object> mine = service.myStats("a@x.com");
        Map<String, Object> summary = (Map<String, Object>) mine.get("summary");
        assertEquals(1, summary.get("trustedReports"));
        assertEquals(1, summary.get("waitingReports"));

        Map<String, Object> theirs = service.myStats("c@x.com");
        Map<String, Object> theirSummary = (Map<String, Object>) theirs.get("summary");
        assertEquals(1, theirSummary.get("duplicateReports"));
        assertEquals(0, theirs.get("points"));
    }

    @Test
    void levelsFollowThePoints() {
        assertEquals(2, service.levelOf("a@x.com"));   // 25 points = Neighbour
        assertEquals(1, service.levelOf("c@x.com"));
        assertEquals(1, service.levelOf("anonymous"));
    }
}