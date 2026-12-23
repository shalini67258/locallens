package com.locallens.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import com.locallens.backend.model.PasswordReset;
import com.locallens.backend.model.PendingSignup;
import com.locallens.backend.model.RevokedToken;
import com.locallens.backend.model.User;
import com.locallens.backend.repository.PasswordResetRepository;
import com.locallens.backend.repository.PendingSignupRepository;
import com.locallens.backend.repository.RevokedTokenRepository;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.security.JwtUtil;

// Tests the whole sign-up, login, logout and password-reset logic with a FAKE inbox and in-memory tables.
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock private UserRepository users;
    @Mock private PendingSignupRepository pending;
    @Mock private PasswordResetRepository resets;
    @Mock private RevokedTokenRepository revoked;
    @Mock private JwtUtil jwt;
    @Mock private EmailChannel mail;

    @InjectMocks private AuthService service;

    private final Map<String, User> userStore = new HashMap<>();
    private final Map<String, PendingSignup> pendingStore = new HashMap<>();
    private final Map<String, PasswordReset> resetStore = new HashMap<>();
    private final List<String> mails = Collections.synchronizedList(new ArrayList<>());

    private static final String GOOD = "LocalLens#2026a";

    @BeforeEach
    void setUp() {
        when(jwt.generateToken(anyString())).thenReturn("token-for-test");
        when(mail.send(anyString(), anyString(), anyString())).thenAnswer(i -> {
            mails.add(i.getArgument(0) + "|" + i.getArgument(1) + "|" + i.getArgument(2));
            return true;
        });

        when(users.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            userStore.put(u.getEmail(), u);
            return u;
        });
        when(users.findByEmail(anyString())).thenAnswer(i -> Optional.ofNullable(userStore.get(i.<String>getArgument(0))));
        when(users.existsByEmail(anyString())).thenAnswer(i -> userStore.containsKey(i.<String>getArgument(0)));

        when(pending.save(any(PendingSignup.class))).thenAnswer(i -> {
            PendingSignup p = i.getArgument(0);
            pendingStore.put(p.getEmail(), p);
            return p;
        });
        when(pending.findById(anyString())).thenAnswer(i -> Optional.ofNullable(pendingStore.get(i.<String>getArgument(0))));
        doAnswer(i -> { pendingStore.remove(i.<String>getArgument(0)); return null; }).when(pending).deleteById(anyString());

        when(resets.save(any(PasswordReset.class))).thenAnswer(i -> {
            PasswordReset r = i.getArgument(0);
            resetStore.put(r.getEmail(), r);
            return r;
        });
        when(resets.findById(anyString())).thenAnswer(i -> Optional.ofNullable(resetStore.get(i.<String>getArgument(0))));
        doAnswer(i -> { resetStore.remove(i.<String>getArgument(0)); return null; }).when(resets).deleteById(anyString());
    }

    // ---------- helpers ----------
    private int status(ResponseStatusException e) {
        return e.getStatusCode().value();
    }

    private void expect(int code, Runnable action) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, action::run);
        assertEquals(code, status(e));
    }

    private String lastCode(String email, String subjectPart) {
        for (int i = mails.size() - 1; i >= 0; i--) {
            String m = mails.get(i);
            if (m.startsWith(email + "|") && m.contains(subjectPart)) {
                Matcher x = Pattern.compile("\\b(\\d{6})\\b").matcher(m);
                if (x.find()) return x.group(1);
            }
        }
        fail("No code mail found for " + email);
        return null;
    }

    private void register(String email) {
        service.startSignup("Test User", email, GOOD, "Hyderabad");
        service.verifySignup(email, lastCode(email, "verification"));
    }

    // ---------- email, name, password and city validation ----------
    @Test
    void malformedEmailsAreRejected() {
        for (String bad : List.of("abc", "a@b", "x@@y.com", "john@.com", "john..doe@gmail.com",
                "john@gmail", "@gmail.com", "john doe@gmail.com", "a@b.c", "john@-bad.com", "john.@gmail.com", "")) {
            expect(400, () -> service.startSignup("Test User", bad, GOOD, "Hyderabad"));
        }
    }

    @Test
    void temporaryEmailAddressesAreRejected() {
        expect(400, () -> service.startSignup("Test User", "someone@mailinator.com", GOOD, "Hyderabad"));
    }

    @Test
    void weakPasswordMissingCityAndBadNameAreRejected() {
        expect(400, () -> service.startSignup("Test User", "a1@gmail.com", "short1", "Hyderabad"));
        expect(400, () -> service.startSignup("Test User", "a2@gmail.com", "onlyletters", "Hyderabad"));
        expect(400, () -> service.startSignup("Test User", "a3@gmail.com", "12345678", "Hyderabad"));
        expect(400, () -> service.startSignup("Test User", "a4@gmail.com", GOOD, ""));
        expect(400, () -> service.startSignup("12345", "a5@gmail.com", GOOD, "Hyderabad"));
    }

    // ---------- sign-up needs the emailed code ----------
    @Test
    void signupSendsACodeAndCreatesNoAccountYet() {
        service.startSignup("Test User", "Real.Person@Gmail.com", GOOD, "Hyderabad");

        assertTrue(userStore.isEmpty(), "no account may exist before the code is entered");
        assertTrue(pendingStore.containsKey("real.person@gmail.com"), "the email is stored lower-case");
        assertEquals(6, lastCode("real.person@gmail.com", "verification").length());
    }

    @Test
    void loginIsBlockedUntilTheEmailIsVerified() {
        service.startSignup("Test User", "wait@gmail.com", GOOD, "Hyderabad");

        expect(403, () -> service.login("wait@gmail.com", GOOD));            // right password, not verified
        expect(400, () -> service.login("wait@gmail.com", "Wrong#Pass1"));  // wrong password: nothing revealed
    }

    @Test
    void theCorrectCodeCreatesAHashedAccountAndLogsYouIn() throws Exception {
        service.startSignup("Test User", "ok@gmail.com", GOOD, "Hyderabad");
        Map<String, Object> answer = service.verifySignup("ok@gmail.com", lastCode("ok@gmail.com", "verification"));

        assertEquals("token-for-test", answer.get("token"));
        User saved = userStore.get("ok@gmail.com");
        assertNotEquals(GOOD, saved.getPassword());
        assertTrue(saved.getPassword().startsWith("$2"), "the password must be stored as a BCrypt hash");
        assertTrue(pendingStore.isEmpty());

        // the welcome email is sent in the background
        long end = System.currentTimeMillis() + 5000;
        boolean welcome = false;
        while (System.currentTimeMillis() < end && !welcome) {
            welcome = mails.stream().anyMatch(m -> m.startsWith("ok@gmail.com|Welcome to LocalLens"));
            if (!welcome) Thread.sleep(50);
        }
        assertTrue(welcome, "a welcome email must be sent after verification");
    }

    @Test
    void aWrongCodeLosesATryAndFiveWrongCodesLockItOut() {
        service.startSignup("Test User", "tries@gmail.com", GOOD, "Hyderabad");
        String real = lastCode("tries@gmail.com", "verification");
        String wrong = real.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) expect(400, () -> service.verifySignup("tries@gmail.com", wrong));
        expect(429, () -> service.verifySignup("tries@gmail.com", real));   // even the right code is refused now
        assertTrue(userStore.isEmpty());
    }

    @Test
    void anExpiredCodeIsRejected() {
        service.startSignup("Test User", "late@gmail.com", GOOD, "Hyderabad");
        String code = lastCode("late@gmail.com", "verification");
        pendingStore.get("late@gmail.com").setExpiresAt(LocalDateTime.now().minusMinutes(1));

        expect(400, () -> service.verifySignup("late@gmail.com", code));
        assertTrue(userStore.isEmpty());
    }

    @Test
    void theSameEmailCannotRegisterTwice() {
        register("twice@gmail.com");
        expect(409, () -> service.startSignup("Other Person", "TWICE@gmail.com", GOOD, "Hyderabad"));
    }

    // ---------- resend limits ----------
    @Test
    void askingForACodeAgainTooSoonIsRefused() {
        service.startSignup("Test User", "fast@gmail.com", GOOD, "Hyderabad");
        expect(429, () -> service.resendSignup("fast@gmail.com"));
    }

    @Test
    void atMostFiveCodesAreSentPerHour() {
        service.startSignup("Test User", "many@gmail.com", GOOD, "Hyderabad");                  // 1st
        for (int i = 0; i < 4; i++) {                                                          // 2nd to 5th
            pendingStore.get("many@gmail.com").setSentAt(LocalDateTime.now().minusMinutes(2));
            service.resendSignup("many@gmail.com");
        }
        pendingStore.get("many@gmail.com").setSentAt(LocalDateTime.now().minusMinutes(2));
        expect(429, () -> service.resendSignup("many@gmail.com"));                              // 6th
    }

    // ---------- login ----------
    @Test
    void loginWorksWithTheRightPasswordOnly() {
        register("login@gmail.com");

        assertEquals("token-for-test", service.login("LOGIN@gmail.com", GOOD).get("token"));
        expect(400, () -> service.login("login@gmail.com", "Wrong#Pass1"));
        expect(400, () -> service.login("nobody@gmail.com", GOOD));
    }

    @Test
    void tooManyWrongPasswordsLockLoginForAWhile() {
        register("lock@gmail.com");
        for (int i = 0; i < 5; i++) expect(400, () -> service.login("lock@gmail.com", "Wrong#Pass1"));
        expect(429, () -> service.login("lock@gmail.com", GOOD));
    }

    // ---------- logout ----------
    @Test
    void logoutRemembersTheTokenAsRevoked() {
        service.logout("Bearer some.jwt.token");

        verify(revoked).save(any(RevokedToken.class));
        verify(revoked).deleteByExpiresAtBefore(any(LocalDateTime.class));
    }

    // ---------- forgot password ----------
    @Test
    void forgotPasswordGivesTheSameAnswerForUnknownEmailsAndSendsNothing() {
        Map<String, Object> answer = service.startReset("ghost@gmail.com");

        assertTrue(answer.get("message").toString().startsWith("If an account exists"));
        assertTrue(mails.stream().noneMatch(m -> m.startsWith("ghost@gmail.com|")));
    }

    @Test
    void passwordResetNeedsTheEmailedCode() {
        register("reset@gmail.com");
        service.startReset("reset@gmail.com");
        String code = lastCode("reset@gmail.com", "password reset");
        String wrong = code.equals("000000") ? "111111" : "000000";

        expect(400, () -> service.finishReset("reset@gmail.com", wrong, "NewPass#2026b"));         // wrong code
        expect(400, () -> service.finishReset("reset@gmail.com", code, "weak"));                   // right code, weak password
        service.finishReset("reset@gmail.com", code, "NewPass#2026b");                             // right code, strong password

        expect(400, () -> service.login("reset@gmail.com", GOOD));                                 // old password is dead
        assertEquals("token-for-test", service.login("reset@gmail.com", "NewPass#2026b").get("token"));
        expect(400, () -> service.finishReset("reset@gmail.com", code, "Another#2026c"));         // the code works once
    }

    @Test
    void resetCodesExpireAndLockAfterFiveWrongTries() {
        register("lockreset@gmail.com");
        service.startReset("lockreset@gmail.com");
        String code = lastCode("lockreset@gmail.com", "password reset");
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) expect(400, () -> service.finishReset("lockreset@gmail.com", wrong, "NewPass#2026b"));
        expect(429, () -> service.finishReset("lockreset@gmail.com", code, "NewPass#2026b"));

        service.startReset("lockreset@gmail.com");  // too soon: refused silently? it must raise the 60-second rule
    }

    @Test
    void anExpiredResetCodeIsRejected() {
        register("old@gmail.com");
        service.startReset("old@gmail.com");
        String code = lastCode("old@gmail.com", "password reset");
        resetStore.get("old@gmail.com").setExpiresAt(LocalDateTime.now().minusMinutes(1));

        expect(400, () -> service.finishReset("old@gmail.com", code, "NewPass#2026b"));
    }
}