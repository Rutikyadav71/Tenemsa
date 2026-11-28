package com.tenemsa.platform.auth.service;

import com.tenemsa.platform.auth.model.AuthChallenge;
import com.tenemsa.platform.auth.repository.AuthChallengeRepository;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.mail.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Emailed one-time codes: the second step of every sign-in, and the proof that whoever creates a company can read
 * the mailbox they gave. A code has 6 digits, works for {@code app.two-factor.code-minutes} (10), can be tried 5 times
 * and used once. A new one can be requested after 30 seconds, up to 4 times per attempt.
 */
@Service
public class AuthChallengeService {

    /** What the browser gets when a code has been sent. */
    public record Started(boolean twoFactorRequired, String challengeId, String maskedEmail, long expiresInSeconds, long resendAfterSeconds) {}

    static final int MAX_ATTEMPTS = 5;
    static final int MAX_SENDS = 4;
    static final long RESEND_SECONDS = 30;
    private static final String SEP = "\u001F";

    private final SecureRandom random = new SecureRandom();

    @Autowired private AuthChallengeRepository challenges;
    @Autowired private EmailService emailService;

    @Value("${app.two-factor.enabled:true}") private boolean enabled;
    @Value("${app.two-factor.code-minutes:10}") private int minutes;

    public boolean isEnabled() { return enabled; }

    // ---- starting -------------------------------------------------------------------

    public Started beginLogin(User user, boolean rememberMe, String deviceLabel, String ip) {
        AuthChallenge c = base(AuthChallenge.Purpose.LOGIN, user.getEmail(), user.getName(), ip);
        c.setUserId(user.getId());
        c.setCompanyId(user.getCompany().getId());
        c.setRememberMe(rememberMe);
        c.setDeviceLabel(deviceLabel);
        return deliver(c, "Confirm it's you", "Use this code to finish signing in to **" + user.getCompany().getName() + "**.");
    }

    /** Holds the sign-up details (password already hashed) until the person proves they can read the mailbox. */
    public Started beginRegistration(String email, String ownerName, String companyName, String passwordHash, String ip) {
        long recent = challenges.countRecentForEmail(email, LocalDateTime.now().minusHours(1));
        if (recent >= 3) throw new ChallengeException("We have already sent several codes to this address. Please wait a while and try again.");
        AuthChallenge c = base(AuthChallenge.Purpose.REGISTER, email, ownerName, ip);
        c.setPayload(companyName + SEP + ownerName + SEP + passwordHash);
        return deliver(c, "Confirm your email", "Use this code to finish creating **" + companyName + "** on Tenemsa.");
    }

    /** companyName, ownerName, passwordHash from a REGISTER challenge. */
    public static String[] unpackRegistration(AuthChallenge c) {
        String[] parts = c.getPayload() == null ? new String[0] : c.getPayload().split(SEP, -1);
        if (parts.length != 3) throw new ChallengeException("This sign-up has expired. Please start again.");
        return parts;
    }

    // ---- checking -------------------------------------------------------------------

    /** Returns the challenge when the code is right; it cannot be used again. Wrong tries are counted even though this throws. */
    @Transactional(noRollbackFor = ChallengeException.class)
    public AuthChallenge verify(String id, String code, AuthChallenge.Purpose expected) {
        AuthChallenge c = id == null ? null : challenges.findById(id).orElse(null);
        if (c == null || c.isConsumed() || c.getPurpose() != expected || c.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ChallengeException("This code has expired. Please start again.");
        }
        if (c.getAttempts() >= MAX_ATTEMPTS) {
            c.setConsumed(true);
            challenges.save(c);
            throw new ChallengeException("Too many wrong codes. Please start again.");
        }
        c.setAttempts(c.getAttempts() + 1);
        String given = code == null ? "" : code.replaceAll("\\s", "");
        boolean ok = MessageDigest.isEqual(hash(c.getId(), given).getBytes(StandardCharsets.UTF_8), c.getCodeHash().getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            challenges.save(c);
            int left = MAX_ATTEMPTS - c.getAttempts();
            throw new ChallengeException(left > 0 ? "That code isn't right. You have " + left + (left == 1 ? " try" : " tries") + " left." : "Too many wrong codes. Please start again.");
        }
        c.setConsumed(true);
        return challenges.save(c);
    }

    @Transactional
    public Started resend(String id) {
        AuthChallenge c = id == null ? null : challenges.findById(id).orElse(null);
        if (c == null || c.isConsumed() || c.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ChallengeException("This code has expired. Please start again.");
        }
        long since = Duration.between(c.getLastSentAt(), LocalDateTime.now()).getSeconds();
        if (since < RESEND_SECONDS) throw new ChallengeException("Please wait " + (RESEND_SECONDS - since) + " seconds before asking for another code.");
        if (c.getSends() >= MAX_SENDS) throw new ChallengeException("No more codes can be sent for this attempt. Please start again.");
        String code = newCode();
        c.setCodeHash(hash(c.getId(), code));
        c.setSends(c.getSends() + 1);
        c.setLastSentAt(LocalDateTime.now());
        c.setExpiresAt(LocalDateTime.now().plusMinutes(minutes));
        challenges.save(c);
        emailService.sendSecurityCodeEmail(c.getEmail(), c.getDisplayName(), "Your new code", "Here is a new code. The earlier one no longer works.", code, minutes);
        return started(c);
    }

    @Scheduled(fixedDelay = 3_600_000L, initialDelay = 600_000L)
    public void cleanup() {
        challenges.deleteExpiredBefore(LocalDateTime.now().minusHours(1));
    }

    // ---- internals ------------------------------------------------------------------

    private AuthChallenge base(AuthChallenge.Purpose purpose, String email, String name, String ip) {
        AuthChallenge c = new AuthChallenge();
        c.setId(UUID.randomUUID().toString().replace("-", ""));
        c.setPurpose(purpose);
        c.setEmail(email);
        c.setDisplayName(name == null ? null : (name.length() > 100 ? name.substring(0, 100) : name));
        c.setIp(ip == null ? null : (ip.length() > 64 ? ip.substring(0, 64) : ip));
        c.setExpiresAt(LocalDateTime.now().plusMinutes(minutes));
        return c;
    }

    private Started deliver(AuthChallenge c, String heading, String intro) {
        String code = newCode();
        c.setCodeHash(hash(c.getId(), code));
        challenges.save(c);
        emailService.sendSecurityCodeEmail(c.getEmail(), c.getDisplayName(), heading, intro, code, minutes);
        return started(c);
    }

    private Started started(AuthChallenge c) {
        return new Started(true, c.getId(), mask(c.getEmail()), minutes * 60L, RESEND_SECONDS);
    }

    private String newCode() { return String.format("%06d", random.nextInt(1_000_000)); }

    static String hash(String id, String code) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest((id + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** "rutik@gmail.com" -> "r***k@gmail.com" */
    static String mask(String email) {
        if (email == null) return "";
        int at = email.indexOf('@');
        if (at < 2) return email.length() > 0 ? "***" + email.substring(Math.max(at, 0)) : "";
        return email.charAt(0) + "***" + email.charAt(at - 1) + email.substring(at);
    }
}
