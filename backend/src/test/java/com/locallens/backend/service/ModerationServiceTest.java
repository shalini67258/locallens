package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.locallens.backend.model.ReportFlag;
import com.locallens.backend.repository.ReportFlagRepository;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock
    private ReportFlagRepository flagRepository;

    @InjectMocks
    private ModerationService service;

    private ReportFlag flag(long postId, String by) {
        ReportFlag f = new ReportFlag();
        f.setPostId(postId);
        f.setFlaggerEmail(by);
        return f;
    }

    private Map<String, Object> card(Long... ids) {
        Map<String, Object> card = new HashMap<>();
        card.put("allIds", List.of(ids));
        return card;
    }

    @Test
    void adminsComeFromConfigurationAndEmailCaseIsIgnored() {
        ReflectionTestUtils.setField(service, "adminEmails", "Admin@Example.com, other@x.com");
        assertTrue(service.isAdmin("admin@example.com"));
        assertTrue(service.isAdmin("OTHER@x.com"));
        assertFalse(service.isAdmin("someone@else.com"));
        assertFalse(service.isAdmin(null));
    }

    @Test
    void whenNoAdminIsConfiguredNobodyIsAdmin() {
        ReflectionTestUtils.setField(service, "adminEmails", "");
        assertFalse(service.isAdmin("admin@example.com"));
    }

    @Test
    void threeDifferentPeopleFlaggingPutsACardUnderReview() {
        when(flagRepository.findByStatus("OPEN")).thenReturn(List.of(
            flag(10, "a@x.com"), flag(10, "b@x.com"), flag(10, "c@x.com")));

        Map<String, Object> card = card(10L);
        service.withFlagInfo(List.of(card));

        assertEquals(3, card.get("flagCount"));
        assertEquals(true, card.get("underReview"));
    }

    @Test
    void twoFlagsAreNotEnough() {
        when(flagRepository.findByStatus("OPEN")).thenReturn(List.of(
            flag(10, "a@x.com"), flag(10, "b@x.com")));

        Map<String, Object> card = card(10L);
        service.withFlagInfo(List.of(card));

        assertEquals(2, card.get("flagCount"));
        assertEquals(false, card.get("underReview"));
    }

    @Test
    void oneAccountFlaggingTwoReportsOfTheSameCardCountsOnce() {
        when(flagRepository.findByStatus("OPEN")).thenReturn(List.of(
            flag(10, "a@x.com"), flag(11, "a@x.com")));

        Map<String, Object> card = card(10L, 11L);
        service.withFlagInfo(List.of(card));

        assertEquals(1, card.get("flagCount"));
    }
}