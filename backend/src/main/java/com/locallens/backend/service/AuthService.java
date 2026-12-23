package com.locallens.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Hashtable;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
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

// Sign-up with an emailed code, login, logout and forgot-password with an emailed code.
// The only way to prove an inbox exists is to send it a code, so no account exists until the code is entered.
// NOTHING in this class writes a code, a password or a token to a log.
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final int CODE_MINUTES = 10;
    private static final int MAX_CODE_TRIES = 5;
    private static final int RESEND_SECONDS = 60;
    private static final int MAX_SENDS_PER_HOUR = 5;
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final long LOGIN_WINDOW_MS = 15 * 60 * 1000L;
    private static final long TOKEN_REMEMBER_DAYS = 31;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern EMAIL = Pattern.compile(
        "^(?!\\.)(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}(?<!\\.)@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}$");
    private static final Pattern NAME = Pattern.compile("^[\\p{L} .'-]{2,60}$");
    private static final Pattern CITY = Pattern.compile("^[\\p{L}0-9 .,'()-]{2,100}$");
    private static final Set<String> DISPOSABLE = Set.of(
        "mailinator.com", "10minutemail.com", "guerrillamail.com", "tempmail.com", "yopmail.com",
        "trashmail.com", "sharklasers.com", "temp-mail.org", "getnada.com", "dispostable.com", "maildrop.cc");

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummyHash = encoder.encode("not-a-real-password-1");
    private final Map<String, Deque<Long>> loginFailures = new ConcurrentHashMap<>();

    @Value("${app.auth.mx-check:true}")
    private boolean mxCheckEnabled;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PendingSignupRepository pendingRepository;

    @Autowired
    private PasswordResetRepository resetRepository;

    @Autowired
    private RevokedTokenRepository revokedRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private EmailChannel emailChannel;

    private record Window(LocalDateTime start, int sends) {
    }

    // ============================================================
    // SIGN UP
    // ============================================================
    public Map<String, Object> startSignup(String name, String emailRaw, String password, String city) {
        String email = normalize(emailRaw);
        checkEmail(email);
        String cleanName = checkName(name);
        checkPassword(password);
        String cleanCity = checkCity(city);

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "An account with this email already exists. Please log in.");
        }

        PendingSignup pending = pendingRepository.findById(email).orElse(null);
        Window window = pending == null
            ? nextWindow(null, null, null)
            : nextWindow(pending.getSentAt(), pending.getWindowStartedAt(), pending.getSendCount());
        if (pending == null) pending = new PendingSignup();

        String code = newCode();
        pending.setEmail(email);
        pending.setName(cleanName);
        pending.setPasswordHash(encoder.encode(password));
        pending.setCity(cleanCity);
        pending.setCodeHash(encoder.encode(code));
        pending.setExpiresAt(LocalDateTime.now().plusMinutes(CODE_MINUTES));
        pending.setAttempts(0);
        pending.setSentAt(LocalDateTime.now());
        pending.setWindowStartedAt(window.start());
        pending.setSendCount(window.sends());
        pendingRepository.save(pending);

        if (!emailChannel.send(email, "Your LocalLens verification code", signupMail(cleanName, code))) {
            pendingRepository.deleteById(email);
            throw unavailable();
        }
        return codeSent(email);
    }

    public Map<String, Object> resendSignup(String emailRaw) {
        String email = normalize(emailRaw);
        PendingSignup pending = pendingRepository.findById(email)
            .orElseThrow(() -> bad("No sign-up is waiting for this email. Please start again."));
        Window window = nextWindow(pending.getSentAt(), pending.getWindowStartedAt(), pending.getSendCount());

        String code = newCode();
        pending.setCodeHash(encoder.encode(code));
        pending.setExpiresAt(LocalDateTime.now().plusMinutes(CODE_MINUTES));
        pending.setAttempts(0);
        pending.setSentAt(LocalDateTime.now());
        pending.setWindowStartedAt(window.start());
        pending.setSendCount(window.sends());
        pendingRepository.save(pending);

        if (!emailChannel.send(email, "Your LocalLens verification code", signupMail(pending.getName(), code))) {
            throw unavailable();
        }
        return codeSent(email);
    }

    public Map<String, Object> verifySignup(String emailRaw, String code) {
        String email = normalize(emailRaw);
        PendingSignup pending = pendingRepository.findById(email)
            .orElseThrow(() -> bad("No sign-up is waiting for this email. Please start again."));

        if (pending.getExpiresAt() == null || pending.getExpiresAt().isBefore(LocalDateTime.now())) {
            pendingRepository.deleteById(email);
            throw bad("The code has expired. Please sign up again.");
        }
        if (pending.getAttempts() >= MAX_CODE_TRIES) {
            pendingRepository.deleteById(email);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong codes. Please sign up again.");
        }
        if (code == null || !encoder.matches(code.trim(), pending.getCodeHash())) {
            pending.setAttempts(pending.getAttempts() + 1);
            pendingRepository.save(pending);
            throw bad("Wrong code. " + (MAX_CODE_TRIES - pending.getAttempts()) + " tries left.");
        }
        if (userRepository.existsByEmail(email)) {
            pendingRepository.deleteById(email);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists. Please log in.");
        }

        User user = new User();
        user.setName(pending.getName());
        user.setEmail(email);
        user.setPassword(pending.getPasswordHash());
        user.setCity(pending.getCity());
        try {
            userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            pendingRepository.deleteById(email);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists. Please log in.");
        }
        pendingRepository.deleteById(email);

        // the welcome email never delays or breaks the sign-up
        String welcomeName = user.getName();
        CompletableFuture.runAsync(() -> sendQuietly(email, "Welcome to LocalLens", welcomeMail(welcomeName)));

        return session(user, "Your email is verified and your account is ready.");
    }

    // ============================================================
    // LOGIN / LOGOUT
    // ============================================================
    public Map<String, Object> login(String emailRaw, String password) {
        String email = normalize(emailRaw);
        throttle(email);

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            encoder.matches("x", dummyHash);   // same time whether or not the account exists

            // a sign-up that was never verified: say so, but only to someone who knows the password
            PendingSignup pending = pendingRepository.findById(email).orElse(null);
            if (pending != null && password != null && encoder.matches(password, pending.getPasswordHash())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Your email is not verified yet. Enter the code we sent you, or ask for a new one.");
            }
            recordFailure(email);
            throw bad("Wrong email or password. New here? Please sign up first.");
        }

        if (password == null || !encoder.matches(password, user.getPassword())) {
            recordFailure(email);
            throw bad("Wrong email or password. New here? Please sign up first.");
        }
        loginFailures.remove(email);
        return session(user, "Login successful!");
    }

    // the token is remembered as revoked (only its SHA-256 fingerprint is stored)
    public Map<String, Object> logout(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ") && authHeader.length() > 7) {
            RevokedToken revoked = new RevokedToken();
            revoked.setTokenHash(sha256(authHeader.substring(7)));
            revoked.setExpiresAt(LocalDateTime.now().plusDays(TOKEN_REMEMBER_DAYS));
            revokedRepository.save(revoked);
            revokedRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        }
        Map<String, Object> answer = new HashMap<>();
        answer.put("message", "You are logged out.");
        return answer;
    }

    // ============================================================
    // FORGOT PASSWORD
    // ============================================================
    public Map<String, Object> startReset(String emailRaw) {
        String email = normalize(emailRaw);
        checkEmail(email);

        // the same answer whether or not the account exists, so nobody can probe which emails are registered
        Map<String, Object> answer = new HashMap<>();
        answer.put("message", "If an account exists for " + email + ", we sent a 6-digit code to it.");
        answer.put("email", email);
        answer.put("expiresInMinutes", CODE_MINUTES);

        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) return answer;

        PasswordReset reset = resetRepository.findById(email).orElse(null);
        Window window = reset == null
            ? nextWindow(null, null, null)
            : nextWindow(reset.getSentAt(), reset.getWindowStartedAt(), reset.getSendCount());
        if (reset == null) reset = new PasswordReset();

        String code = newCode();
        reset.setEmail(email);
        reset.setCodeHash(encoder.encode(code));
        reset.setExpiresAt(LocalDateTime.now().plusMinutes(CODE_MINUTES));
        reset.setAttempts(0);
        reset.setSentAt(LocalDateTime.now());
        reset.setWindowStartedAt(window.start());
        reset.setSendCount(window.sends());
        resetRepository.save(reset);

        String text = "Hi " + user.getName() + ",\n\nYour LocalLens password reset code is:\n\n    " + code
            + "\n\nIt expires in " + CODE_MINUTES + " minutes. If you did not ask for this, ignore this email: your password stays the same.\n\n- LocalLens";
        if (!emailChannel.send(email, "Your LocalLens password reset code", text)) {
            resetRepository.deleteById(email);
            log.warn("A password reset email could not be sent");   // no address, no code
        }
        return answer;
    }

    public Map<String, Object> finishReset(String emailRaw, String code, String newPassword) {
        String email = normalize(emailRaw);
        PasswordReset reset = resetRepository.findById(email)
            .orElseThrow(() -> bad("Ask for a new code first."));

        if (reset.getExpiresAt() == null || reset.getExpiresAt().isBefore(LocalDateTime.now())) {
            resetRepository.deleteById(email);
            throw bad("The code has expired. Please ask for a new one.");
        }
        if (reset.getAttempts() >= MAX_CODE_TRIES) {
            resetRepository.deleteById(email);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong codes. Please ask for a new one.");
        }
        if (code == null || !encoder.matches(code.trim(), reset.getCodeHash())) {
            reset.setAttempts(reset.getAttempts() + 1);
            resetRepository.save(reset);
            throw bad("Wrong code. " + (MAX_CODE_TRIES - reset.getAttempts()) + " tries left.");
        }
        checkPassword(newPassword);

        User user = userRepository.findByEmail(email).orElseThrow(() -> bad("This account no longer exists."));
        user.setPassword(encoder.encode(newPassword));
        userRepository.save(user);
        resetRepository.deleteById(email);
        loginFailures.remove(email);

        Map<String, Object> answer = new HashMap<>();
        answer.put("message", "Password changed. Please log in with your new password.");
        return answer;
    }

    // ============================================================
    // CHECKS AND HELPERS
    // ============================================================
    public static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is not available");
        }
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private void checkEmail(String email) {
        if (email.isEmpty() || email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw bad("Enter a valid email address.");
        }
        String domain = email.substring(email.indexOf('@') + 1);
        if (DISPOSABLE.contains(domain)) {
            throw bad("Temporary email addresses are not allowed. Please use your real email.");
        }
        if (mxCheckEnabled && !domainCanReceiveMail(domain)) {
            throw bad("This email domain cannot receive mail. Please check the spelling.");
        }
    }

    // does this domain exist and accept mail? (a network failure never blocks a real person)
    private boolean domainCanReceiveMail(String domain) {
        try {
            Hashtable<String, String> env = new Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("com.sun.jndi.dns.timeout.initial", "3000");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            DirContext ctx = new InitialDirContext(env);
            Attributes attrs = ctx.getAttributes(domain, new String[] {"MX"});
            ctx.close();
            Attribute mx = attrs.get("MX");
            return mx != null && mx.size() > 0;
        } catch (NameNotFoundException e) {
            return false;
        } catch (NamingException e) {
            return true;
        }
    }

    private String checkName(String name) {
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (!NAME.matcher(n).matches()) throw bad("Enter your name (2 to 60 letters).");
        return n;
    }

    private String checkCity(String city) {
        String c = city == null ? "" : city.trim().replaceAll("\\s+", " ");
        if (!CITY.matcher(c).matches()) throw bad("Enter your city (2 to 100 characters).");
        return c;
    }

    private void checkPassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 72
                || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw bad("The password needs 8 to 72 characters, with letters and numbers.");
        }
    }

    private String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    // 60 seconds between sends, at most 5 sends per hour
    private Window nextWindow(LocalDateTime sentAt, LocalDateTime windowStart, Integer sends) {
        LocalDateTime now = LocalDateTime.now();
        if (sentAt != null && sentAt.plusSeconds(RESEND_SECONDS).isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Please wait a minute before asking for another code.");
        }
        if (windowStart == null || windowStart.plusHours(1).isBefore(now)) return new Window(now, 1);

        int used = sends == null ? 0 : sends;
        if (used >= MAX_SENDS_PER_HOUR) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many codes requested. Please try again in an hour.");
        }
        return new Window(windowStart, used + 1);
    }

    private void throttle(String email) {
        Deque<Long> queue = loginFailures.computeIfAbsent(email, k -> new ArrayDeque<>());
        synchronized (queue) {
            long cutoff = System.currentTimeMillis() - LOGIN_WINDOW_MS;
            while (!queue.isEmpty() && queue.peekFirst() < cutoff) queue.pollFirst();
            if (queue.size() >= MAX_LOGIN_FAILURES) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many wrong attempts. Please wait 15 minutes, or use Forgot password.");
            }
        }
    }

    private void recordFailure(String email) {
        Deque<Long> queue = loginFailures.computeIfAbsent(email, k -> new ArrayDeque<>());
        synchronized (queue) {
            queue.addLast(System.currentTimeMillis());
        }
    }

    private void sendQuietly(String to, String subject, String body) {
        try {
            emailChannel.send(to, subject, body);
        } catch (Exception e) {
            log.warn("A welcome email could not be sent");
        }
    }

    private String signupMail(String name, String code) {
        return "Hi " + name + ",\n\nYour LocalLens verification code is:\n\n    " + code
            + "\n\nIt expires in " + CODE_MINUTES + " minutes. If you did not try to sign up, ignore this email.\n\n- LocalLens";
    }

    private String welcomeMail(String name) {
        return "Hi " + name + ",\n\nWelcome to LocalLens. Your email is verified and your account is ready.\n\n"
            + "A few tips:\n"
            + " - Allow your location to see what is happening around you.\n"
            + " - Report what you see, once per incident. Neighbours confirm it, and you earn points when it is trusted.\n"
            + " - Confirm or deny other reports to help your area stay informed.\n\n"
            + "Never share your password or a code with anyone. LocalLens will never ask for them.\n\n- The LocalLens team";
    }

    private Map<String, Object> codeSent(String email) {
        Map<String, Object> answer = new HashMap<>();
        answer.put("message", "We sent a 6-digit code to " + email + ".");
        answer.put("email", email);
        answer.put("expiresInMinutes", CODE_MINUTES);
        return answer;
    }

    private Map<String, Object> session(User user, String message) {
        Map<String, Object> answer = new HashMap<>();
        answer.put("token", jwtUtil.generateToken(user.getEmail()));
        answer.put("name", user.getName());
        answer.put("email", user.getEmail());
        answer.put("city", user.getCity() == null ? "" : user.getCity());
        answer.put("message", message);
        return answer;
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "We could not send an email to this address. Check that it is a real address, and that the server's email settings are configured.");
    }
}