package com.tenemsa.platform.recruitment.careers;

import com.tenemsa.platform.mail.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Job alerts without accounts. Signing up sends a confirmation email (nothing is sent before it is confirmed, so nobody can
 * subscribe someone else's address), and every email carries a one-click unsubscribe link. A daily job sends the jobs posted since the last email.
 */
@Service
public class JobAlertService {

    private static final Logger log = LoggerFactory.getLogger(JobAlertService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]{2,}$");
    private static final Set<String> MODES = Set.of("ONSITE", "HYBRID", "REMOTE"), TYPES = Set.of("FULL_TIME", "PART_TIME", "CONTRACT", "INTERN"), FREQ = Set.of("DAILY", "WEEKLY");
    private static final int MAX_PER_EMAIL = 5, MAX_JOBS_IN_EMAIL = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Search(String keywords, String location, String workMode, String type, String department, String company) {}

    private final JobAlertRepository alerts; private final JobBoardService board; private final EmailService email;

    public JobAlertService(JobAlertRepository alerts, JobBoardService board, EmailService email) { this.alerts = alerts; this.board = board; this.email = email; }

    /** Always answers the same way, so the form cannot be used to find out which addresses already have alerts. */
    @Transactional
    public void subscribe(String address, Search s, String frequency, String honeypot) {
        if (honeypot != null && !honeypot.isBlank()) return;
        String to = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(to).matches() || to.length() > 160) throw new IllegalArgumentException("Enter a valid email address.");
        String f = frequency == null ? "DAILY" : frequency.trim().toUpperCase(Locale.ROOT);
        if (!FREQ.contains(f)) throw new IllegalArgumentException("Choose daily or weekly.");
        String wm = up(s.workMode()), ty = up(s.type());
        if (!wm.isEmpty() && !MODES.contains(wm)) wm = "";
        if (!ty.isEmpty() && !TYPES.contains(ty)) ty = "";
        String kw = cut(s.keywords(), 80), loc = cut(s.location(), 80), dep = cut(s.department(), 80), co = cut(s.company(), 80);
        if (kw.isEmpty() && loc.isEmpty() && wm.isEmpty() && ty.isEmpty() && dep.isEmpty() && co.isEmpty()) throw new IllegalArgumentException("Choose at least one thing to watch: a keyword, a place, a type or a company.");

        for (JobAlert a : alerts.findByEmailIgnoreCase(to))        // the same search again: just send the confirmation again
            if (same(a, kw, loc, wm, ty, dep, co)) { if (!a.isConfirmed()) email.sendJobAlertConfirm(to, summary(a), a.getToken()); a.setFrequency(f); return; }
        if (alerts.countByEmailIgnoreCase(to) >= MAX_PER_EMAIL) throw new IllegalArgumentException("You already have " + MAX_PER_EMAIL + " alerts. Remove one from its email before adding another.");

        JobAlert a = new JobAlert();
        a.setEmail(to); a.setToken(newToken()); a.setFrequency(f);
        a.setKeywords(kw); a.setLocation(loc); a.setWorkMode(wm); a.setJobType(ty); a.setDepartment(dep); a.setCompanySlug(co);
        alerts.save(a);
        email.sendJobAlertConfirm(to, summary(a), a.getToken());
    }

    @Transactional
    public boolean confirm(String token) {
        JobAlert a = token == null ? null : alerts.findByToken(token.trim()).orElse(null);
        if (a == null) return false;
        if (!a.isConfirmed()) { a.setConfirmed(true); a.setConfirmedAt(LocalDateTime.now()); }
        return true;
    }

    @Transactional
    public boolean unsubscribe(String token) {
        JobAlert a = token == null ? null : alerts.findByToken(token.trim()).orElse(null);
        if (a == null) return false;
        alerts.delete(a);
        return true;
    }

    /** Every morning: send each confirmed alert the jobs posted since its last email, and drop sign-ups nobody confirmed. */
    @Scheduled(cron = "${jobs.alerts.cron:0 30 7 * * *}")
    public void sendDue() {
        try {
            alerts.deleteByConfirmedFalseAndCreatedAtBefore(LocalDateTime.now().minusDays(3));
            LocalDateTime now = LocalDateTime.now();
            for (JobAlert a : alerts.findByConfirmedTrueOrderByIdAsc()) {
                try { sendOne(a, now); } catch (RuntimeException e) { log.warn("Job alert {} failed: {}", a.getId(), e.getMessage()); }
            }
        } catch (RuntimeException e) { log.warn("Job alert run failed: {}", e.getMessage()); }
    }

    /** Package-visible so a test can run one alert without waiting for the schedule. */
    @Transactional
    public int sendOne(JobAlert a, LocalDateTime now) {
        Duration gap = "WEEKLY".equals(a.getFrequency()) ? Duration.ofDays(7).minusHours(4) : Duration.ofHours(20);
        if (a.getLastSentAt() != null && Duration.between(a.getLastSentAt(), now).compareTo(gap) < 0) return 0;
        LocalDateTime since = a.getLastSentAt() != null ? a.getLastSentAt() : a.getConfirmedAt() != null ? a.getConfirmedAt() : a.getCreatedAt();
        List<Map<String, Object>> jobs = board.newSince(a.getKeywords(), a.getLocation(), a.getJobType(), a.getWorkMode(), a.getDepartment(), a.getCompanySlug(), since, MAX_JOBS_IN_EMAIL);
        if (jobs.isEmpty()) return 0;
        List<String> lines = new ArrayList<>();
        for (Map<String, Object> j : jobs) {
            @SuppressWarnings("unchecked") Map<String, Object> co = (Map<String, Object>) j.get("company");
            lines.add("**" + j.get("title") + "** at " + co.get("name") + (j.get("location") == null ? "" : " (" + j.get("location") + ")") + ": /jobs/" + j.get("id"));
        }
        if (email.sendJobAlertDigest(a.getEmail(), summary(a), lines, "/jobs" + query(a), a.getToken())) { a.setLastSentAt(now); alerts.save(a); return jobs.size(); }
        return 0;
    }

    // ---- helpers ----
    static String summary(JobAlert a) {
        List<String> p = new ArrayList<>();
        if (!blank(a.getKeywords())) p.add("\"" + a.getKeywords() + "\"");
        if (!blank(a.getDepartment())) p.add(a.getDepartment());
        if (!blank(a.getJobType())) p.add(a.getJobType().replace('_', ' ').toLowerCase(Locale.ROOT));
        if (!blank(a.getWorkMode())) p.add(a.getWorkMode().toLowerCase(Locale.ROOT));
        if (!blank(a.getLocation())) p.add("in " + a.getLocation());
        if (!blank(a.getCompanySlug())) p.add("at " + a.getCompanySlug());
        return String.join(", ", p);
    }

    private static String query(JobAlert a) {
        StringBuilder q = new StringBuilder();
        add(q, "q", a.getKeywords()); add(q, "location", a.getLocation()); add(q, "workMode", a.getWorkMode()); add(q, "type", a.getJobType());
        add(q, "department", a.getDepartment() == null ? null : a.getDepartment().toLowerCase(Locale.ROOT)); add(q, "company", a.getCompanySlug());
        return q.toString();
    }
    private static void add(StringBuilder q, String k, String v) { if (!blank(v)) q.append(q.length() == 0 ? '?' : '&').append(k).append('=').append(URLEncoder.encode(v, StandardCharsets.UTF_8)); }
    private static boolean same(JobAlert a, String kw, String loc, String wm, String ty, String dep, String co) {
        return eq(a.getKeywords(), kw) && eq(a.getLocation(), loc) && eq(a.getWorkMode(), wm) && eq(a.getJobType(), ty) && eq(a.getDepartment(), dep) && eq(a.getCompanySlug(), co);
    }
    private static boolean eq(String x, String y) { return (x == null ? "" : x).equalsIgnoreCase(y == null ? "" : y); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String up(String s) { return s == null ? "" : s.trim().toUpperCase(Locale.ROOT); }
    private static String cut(String s, int max) { String t = s == null ? "" : s.strip(); return t.length() > max ? t.substring(0, max) : t; }
    private static String newToken() { byte[] b = new byte[32]; RANDOM.nextBytes(b); return HexFormat.of().formatHex(b); }
}
