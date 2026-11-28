package com.tenemsa.platform.feedback.service;

import com.tenemsa.platform.company.model.Company;
import com.tenemsa.platform.company.repository.CompanyRepository;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.feedback.model.ProductFeedback;
import com.tenemsa.platform.feedback.repository.ProductFeedbackRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The people's side of feedback: send it, and see what became of it. */
@Service
public class FeedbackService {

    public static final int MAX_PER_HOUR = 5;

    public record SubmitRequest(Integer rating, String category, String area, String message, String wantedFeatures, String pagePath) {}

    private final ProductFeedbackRepository repo;
    private final CompanyRepository companies;

    public FeedbackService(ProductFeedbackRepository repo, CompanyRepository companies) { this.repo = repo; this.companies = companies; }

    /** Removes control characters and trims; keeps line breaks. */
    static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").replace("\r\n", "\n").trim();
    }

    public ProductFeedback submit(Long companyId, User user, SubmitRequest r) {
        int rating = r.rating() == null ? 0 : r.rating();
        if (rating < 1 || rating > 5) throw new IllegalArgumentException("Please choose a rating from 1 to 5 stars.");
        String category = r.category() == null ? "" : r.category().trim().toUpperCase(Locale.ROOT);
        if (!ProductFeedback.CATEGORIES.contains(category)) throw new IllegalArgumentException("Please choose what kind of feedback this is.");
        String area = r.area() == null || r.area().isBlank() ? "GENERAL" : r.area().trim().toUpperCase(Locale.ROOT);
        if (!ProductFeedback.AREAS.contains(area)) throw new IllegalArgumentException("Please choose which part of Tenemsa this is about.");
        String message = clean(r.message());
        if (message.length() < 10) throw new IllegalArgumentException("Tell us a little more: at least 10 characters.");
        if (message.length() > 4000) throw new IllegalArgumentException("Please keep the feedback under 4,000 characters.");
        String wanted = clean(r.wantedFeatures());
        if (wanted.length() > 2000) throw new IllegalArgumentException("Please keep the feature wishes under 2,000 characters.");

        long recent = repo.countByCompanyIdAndSubmitterEmpIdAndCreatedAtAfter(companyId, user.getEmpId(), LocalDateTime.now().minusHours(1));
        if (recent >= MAX_PER_HOUR) throw new IllegalArgumentException("You have sent several pieces of feedback in the last hour. Please try again a little later.");

        Company company = companies.findById(companyId).orElseThrow();
        ProductFeedback f = new ProductFeedback();
        f.setCompanyId(companyId);
        f.setCompanyName(company.getName());
        f.setSubmitterEmpId(user.getEmpId());
        f.setSubmitterName(user.getName() == null ? "Unknown" : user.getName());
        f.setSubmitterRole(user.getRole() == null ? null : user.getRole().name());
        f.setRating(rating); f.setCategory(category); f.setArea(area);
        f.setMessage(message);
        f.setWantedFeatures(wanted.isEmpty() ? null : wanted);
        String path = r.pagePath() == null ? "" : r.pagePath().trim();
        // Only the page path is kept, never a query string, so nothing private rides along.
        if (path.startsWith("/") && path.length() <= 200 && !path.contains("?") && !path.contains("#")) f.setPagePath(path);
        return repo.save(f);
    }

    public List<Map<String, Object>> mine(Long companyId, Integer empId) {
        return repo.findTop50ByCompanyIdAndSubmitterEmpIdOrderByCreatedAtDesc(companyId, empId).stream().map(f -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", f.getId()); m.put("rating", f.getRating()); m.put("category", f.getCategory()); m.put("area", f.getArea());
            m.put("message", f.getMessage()); m.put("wantedFeatures", f.getWantedFeatures()); m.put("status", f.getStatus());
            m.put("reply", f.getPublicReply()); m.put("createdAt", f.getCreatedAt()); m.put("updatedAt", f.getUpdatedAt());
            return m;
        }).toList();
    }
}
