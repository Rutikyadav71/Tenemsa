package com.tenemsa.platform.platformadmin.service;

import com.tenemsa.platform.feedback.model.ProductFeedback;
import com.tenemsa.platform.feedback.repository.ProductFeedbackRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/** The Tenemsa team's inbox for feedback from every company. Read, triage, answer; nothing is emailed. */
@Service
@ConditionalOnProperty(name = "platform.enabled", havingValue = "true")
public class PlatformFeedbackService {

    public record UpdateRequest(String status, String adminNote, String publicReply) {}

    private final ProductFeedbackRepository repo;
    private final JdbcTemplate jdbc;
    private final NotificationService notifications;
    private final PlatformAuditService audit;

    public PlatformFeedbackService(ProductFeedbackRepository repo, JdbcTemplate jdbc, NotificationService notifications, PlatformAuditService audit) {
        this.repo = repo; this.jdbc = jdbc; this.notifications = notifications; this.audit = audit;
    }

    private static String like(String q) {
        String t = q == null ? "" : q.trim().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "");
        return t.isEmpty() ? "%" : "%" + t + "%";
    }

    private static String upper(String s) { return s == null ? "" : s.trim().toUpperCase(Locale.ROOT); }

    static Map<String, Object> row(ProductFeedback f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", f.getId()); m.put("companyId", f.getCompanyId()); m.put("companyName", f.getCompanyName());
        m.put("submitterName", f.getSubmitterName()); m.put("submitterRole", f.getSubmitterRole());
        m.put("rating", f.getRating()); m.put("category", f.getCategory()); m.put("area", f.getArea());
        m.put("message", f.getMessage()); m.put("wantedFeatures", f.getWantedFeatures()); m.put("pagePath", f.getPagePath());
        m.put("status", f.getStatus()); m.put("adminNote", f.getAdminNote()); m.put("publicReply", f.getPublicReply());
        m.put("handledBy", f.getHandledBy()); m.put("createdAt", f.getCreatedAt()); m.put("updatedAt", f.getUpdatedAt());
        return m;
    }

    public Map<String, Object> list(String status, String category, String area, Integer rating, String q, int page, int size) {
        String st = upper(status), cat = upper(category), ar = upper(area);
        if (!st.isEmpty() && !ProductFeedback.STATUSES.contains(st)) throw new PlatformException(400, "Unknown status.");
        if (!cat.isEmpty() && !ProductFeedback.CATEGORIES.contains(cat)) throw new PlatformException(400, "Unknown category.");
        if (!ar.isEmpty() && !ProductFeedback.AREAS.contains(ar)) throw new PlatformException(400, "Unknown area.");
        int r = rating == null ? 0 : rating;
        if (r < 0 || r > 5) throw new PlatformException(400, "Rating must be 1 to 5.");
        Page<ProductFeedback> p = repo.search(st, cat, ar, r, like(q), PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50)));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", p.getContent().stream().map(PlatformFeedbackService::row).toList());
        out.put("page", p.getNumber()); out.put("totalPages", p.getTotalPages()); out.put("totalElements", p.getTotalElements());
        return out;
    }

    private Map<String, Long> counts(String column) {
        Map<String, Long> m = new LinkedHashMap<>();
        jdbc.query("SELECT " + column + " AS k, COUNT(*) AS n FROM product_feedback GROUP BY " + column + " ORDER BY n DESC",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> { m.put(rs.getString("k"), rs.getLong("n")); });
        return m;
    }

    public Map<String, Object> summary() {
        Map<String, Object> out = new LinkedHashMap<>();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM product_feedback", Long.class);
        Double avg = jdbc.queryForObject("SELECT AVG(rating) FROM product_feedback", Double.class);
        out.put("total", total == null ? 0 : total);
        out.put("averageRating", avg == null ? 0.0 : Math.round(avg * 10.0) / 10.0);
        out.put("byStatus", counts("status")); out.put("byCategory", counts("category"));
        out.put("byArea", counts("area")); out.put("byRating", counts("rating"));
        Long fresh = jdbc.queryForObject("SELECT COUNT(*) FROM product_feedback WHERE status = 'NEW'", Long.class);
        out.put("newCount", fresh == null ? 0 : fresh);
        List<Map<String, Object>> trend = new ArrayList<>();
        jdbc.query("SELECT CAST(created_at AS DATE) AS d, COUNT(*) AS n, AVG(rating) AS a FROM product_feedback WHERE created_at >= ? "
                        + "GROUP BY CAST(created_at AS DATE) ORDER BY d",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Map<String, Object> t = new LinkedHashMap<>();
                    t.put("day", rs.getDate("d").toString()); t.put("count", rs.getLong("n"));
                    t.put("average", Math.round(rs.getDouble("a") * 10.0) / 10.0);
                    trend.add(t);
                }, LocalDateTime.now().minusDays(30));
        out.put("trend", trend);
        return out;
    }

    /** Wishes people wrote under "What would you like us to add?", newest first, for roadmap planning. */
    public List<Map<String, Object>> wishes() {
        return repo.search("", "", "", 0, "%", PageRequest.of(0, 200)).getContent().stream()
                .filter(f -> f.getWantedFeatures() != null && !f.getWantedFeatures().isBlank())
                .map(f -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("id", f.getId()); m.put("companyName", f.getCompanyName());
                    m.put("wish", f.getWantedFeatures()); m.put("createdAt", f.getCreatedAt()); return m; }).toList();
    }

    public Map<String, Object> update(long id, UpdateRequest r, Long adminId, String adminEmail, String ip) {
        ProductFeedback f = repo.findById(id).orElseThrow(() -> new PlatformException(404, "That feedback no longer exists."));
        String before = f.getStatus();
        String beforeReply = f.getPublicReply() == null ? "" : f.getPublicReply();
        if (r.status() != null && !r.status().isBlank()) {
            String st = upper(r.status());
            if (!ProductFeedback.STATUSES.contains(st) || st.equals("NEW") && !before.equals("NEW")) throw new PlatformException(400, "Choose Read, Planned, Done or Declined.");
            f.setStatus(st);
        }
        if (r.adminNote() != null) {
            String n = r.adminNote().trim();
            if (n.length() > 2000) throw new PlatformException(400, "The private note can be up to 2,000 characters.");
            f.setAdminNote(n.isEmpty() ? null : n);
        }
        if (r.publicReply() != null) {
            String n = r.publicReply().trim();
            if (n.length() > 1000) throw new PlatformException(400, "The reply can be up to 1,000 characters.");
            f.setPublicReply(n.isEmpty() ? null : n);
        }
        f.setHandledBy(adminEmail);
        f.setUpdatedAt(LocalDateTime.now());
        repo.save(f);

        boolean statusChanged = !before.equals(f.getStatus());
        boolean replyChanged = f.getPublicReply() != null && !f.getPublicReply().equals(beforeReply);
        // Opening a message marks it read; that alone is not worth a notification to the person.
        boolean worthTelling = replyChanged || (statusChanged && !f.getStatus().equals("READ"));
        if (worthTelling) {
            String text = replyChanged ? "The Tenemsa team replied to your feedback: " + abbreviate(f.getPublicReply())
                    : "Your feedback is now marked " + f.getStatus().toLowerCase(Locale.ROOT) + ".";
            notifications.sendInAppOnly(f.getCompanyId(), List.of(f.getSubmitterEmpId()), "FEEDBACK", text);
        }
        if (statusChanged || replyChanged) {
            audit.record(adminId, adminEmail, "FEEDBACK_UPDATED", f.getCompanyId(), f.getCompanyName(),
                    "Feedback #" + f.getId() + ": " + before + " to " + f.getStatus() + (replyChanged ? ", replied" : ""), ip);
        }
        return row(f);
    }

    private static String abbreviate(String s) { return s.length() <= 140 ? s : s.substring(0, 137) + "…"; }
}
