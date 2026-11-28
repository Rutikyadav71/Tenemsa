package com.tenemsa.platform.security.captcha;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The human check in front of sign-in, company sign-up and password reset.
 *
 * Two modes. When a Cloudflare Turnstile secret is configured (app.captcha.turnstile-secret) the browser shows the
 * Turnstile widget and this class checks its token with Cloudflare. Otherwise the server draws its own
 * character picture (see CaptchaImage). Either way every challenge can be used once, and expires after five minutes.
 *
 * Pictures are kept in memory. With several backend instances a picture must be answered by the instance that
 * issued it, so put a sticky session on the load balancer or use Turnstile, which has no such limit.
 */
@Service
public class CaptchaService {
    private static final Logger log = LoggerFactory.getLogger(CaptchaService.class);
    private static final long TTL_MS = 5 * 60_000L;
    private static final int MAX_OPEN = 5_000;
    private static final Pattern SUCCESS = Pattern.compile("\"success\"\\s*:\\s*true");

    /** What the browser needs to show the check. */
    public record Challenge(boolean enabled, String provider, String siteKey, String id, String image, long expiresInSeconds) {}

    private record Entry(String answer, long expiresAt) {}

    private final ConcurrentHashMap<String, Entry> open = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    @Value("${app.captcha.enabled:true}") private boolean enabled;
    @Value("${app.captcha.turnstile-secret:}") private String turnstileSecret;
    @Value("${app.captcha.turnstile-site-key:}") private String turnstileSiteKey;

    public boolean isEnabled() { return enabled; }
    private boolean turnstile() { return turnstileSecret != null && !turnstileSecret.isBlank(); }

    public Challenge create() {
        if (!enabled) return new Challenge(false, "none", "", "", "", 0);
        if (turnstile()) return new Challenge(true, "turnstile", turnstileSiteKey, "", "", 0);
        evictExpired();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(CaptchaImage.ALPHABET.charAt(random.nextInt(CaptchaImage.ALPHABET.length())));
        String answer = sb.toString();
        try {
            byte[] png = CaptchaImage.render(answer, new Random(random.nextLong()));
            String id = UUID.randomUUID().toString().replace("-", "");
            open.put(id, new Entry(answer, System.currentTimeMillis() + TTL_MS));
            return new Challenge(true, "image", "", id, "data:image/png;base64," + Base64.getEncoder().encodeToString(png), TTL_MS / 1000);
        } catch (Exception e) {
            // Drawing failed (should not happen). Fail closed: no picture means nobody gets through.
            log.error("Could not draw the human check picture", e);
            throw new HumanCheckException("The human check is unavailable right now. Please try again in a moment.");
        }
    }

    /** Throws {@link HumanCheckException} unless the proof is valid. Each picture is consumed by its first answer. */
    public void require(CaptchaProof proof, String clientIp) {
        if (!enabled) return;
        if (proof == null) throw new HumanCheckException("Please complete the human check.");
        if (turnstile()) {
            if (proof.token() == null || proof.token().isBlank() || !verifyTurnstile(proof.token(), clientIp)) {
                throw new HumanCheckException("The human check failed. Please try again.");
            }
            return;
        }
        if (proof.id() == null || proof.answer() == null) throw new HumanCheckException("Please type the characters from the picture.");
        Entry e = open.remove(proof.id());
        if (e == null || e.expiresAt() < System.currentTimeMillis()) {
            throw new HumanCheckException("The picture has expired. A new one has been loaded; please try again.");
        }
        if (!e.answer().equalsIgnoreCase(proof.answer().trim())) {
            throw new HumanCheckException("Those characters don't match the picture. A new one has been loaded.");
        }
    }

    private boolean verifyTurnstile(String token, String ip) {
        try {
            String body = "secret=" + enc(turnstileSecret) + "&response=" + enc(token) + (ip == null || ip.isBlank() ? "" : "&remoteip=" + enc(ip));
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://challenges.cloudflare.com/turnstile/v0/siteverify"))
                    .timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            return res.statusCode() == 200 && SUCCESS.matcher(res.body()).find();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("Turnstile verification failed: {}", e.getMessage());
            return false;
        }
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private void evictExpired() {
        long now = System.currentTimeMillis();
        open.entrySet().removeIf(e -> e.getValue().expiresAt() < now);
        // A flood of requests for pictures must not be able to fill memory: drop everything when far over the limit.
        if (open.size() > MAX_OPEN) open.clear();
    }
}
