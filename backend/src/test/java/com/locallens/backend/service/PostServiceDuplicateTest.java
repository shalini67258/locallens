package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.Post;
import com.locallens.backend.repository.CommentRepository;
import com.locallens.backend.repository.PostRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PostServiceDuplicateTest {

    @Mock
    private PostRepository postRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private AiService aiService;

    @Mock
    private AlertService alertService;

    @InjectMocks
    private PostService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "similarityService", new SimilarityService());
        ReflectionTestUtils.setField(service, "incidentPolicy", new IncidentPolicy());

        // A already reported "Power cut since morning" 30 minutes ago
        Post earlier = new Post();
        earlier.setId(1L);
        earlier.setPostedBy("a@x.com");
        earlier.setArea("Kukatpally");
        earlier.setCategory("Power Cut");
        earlier.setContent("Power cut since morning");
        earlier.setCreatedAt(LocalDateTime.now().minusMinutes(30));

        when(postRepository.findSimilarPostsBetween(anyString(), anyString(), any(), any()))
            .thenReturn(List.of(earlier));
    }

    private Post newReport(String by, String text) {
        Post p = new Post();
        p.setPostedBy(by);
        p.setArea("Kukatpally");
        p.setCategory("Power Cut");
        p.setContent(text);
        return p;
    }

    @Test
    void aMemberCannotReportTheSameIncidentTwice() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
            () -> service.createPost(newReport("a@x.com", "No current since morning")));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test
    void anotherMemberMayReportTheSameIncident() {
        assertDoesNotThrow(() -> service.createPost(newReport("b@x.com", "No current since morning")));
    }

    @Test
    void aDifferentIncidentFromTheSameMemberIsAllowed() {
        assertDoesNotThrow(() -> service.createPost(newReport("a@x.com", "Transformer issue causing voltage fluctuation")));
    }
}