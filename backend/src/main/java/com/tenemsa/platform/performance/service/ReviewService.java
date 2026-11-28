package com.tenemsa.platform.performance.service;

import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.performance.model.Review;
import com.tenemsa.platform.performance.model.ReviewCycle;
import com.tenemsa.platform.performance.repository.ReviewCycleRepository;
import com.tenemsa.platform.performance.repository.ReviewRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Review cycles. An admin creates a cycle and opens it, which gives everyone active a review. The person writes a self-review, the manager
 * writes theirs, and the manager (or an admin) decides when to share it. Until it is shared the person cannot see the manager's rating or words.
 */
@Service
public class ReviewService {

    private final ReviewCycleRepository cycles;
    private final ReviewRepository reviews;
    private final PeopleLookup people;
    private final NotificationService notifications;

    public ReviewService(ReviewCycleRepository cycles, ReviewRepository reviews, PeopleLookup people, NotificationService notifications) {
        this.cycles = cycles; this.reviews = reviews; this.people = people; this.notifications = notifications;
    }

    private static String clean(String s, int min, int max, String what) {
        String t = s == null ? "" : s.trim();
        if (t.length() < min || t.length() > max) throw new IllegalArgumentException(what + " needs " + min + " to " + max + " characters.");
        return t;
    }
    private static int rating(Integer r) { if (r == null || r < 1 || r > 5) throw new IllegalArgumentException("Choose a rating from 1 to 5."); return r; }

    // ---- cycles (admin) ----
    @Transactional
    public ReviewCycle createCycle(Long companyId, String name, String start, String end) {
        LocalDate s, e;
        try { s = LocalDate.parse(start); e = LocalDate.parse(end); } catch (Exception x) { throw new IllegalArgumentException("Choose the start and end dates."); }
        if (e.isBefore(s)) throw new IllegalArgumentException("The end date can't be before the start date.");
        ReviewCycle c = new ReviewCycle();
        c.setCompanyId(companyId); c.setName(clean(name, 3, 80, "The cycle name")); c.setStartDate(s); c.setEndDate(e); c.setStatus("DRAFT");
        return cycles.save(c);
    }

    @Transactional
    public ReviewCycle open(Long companyId, Long id) {
        ReviewCycle c = cycle(companyId, id);
        if (!"DRAFT".equals(c.getStatus())) throw new IllegalArgumentException("Only a draft cycle can be opened.");
        if (cycles.findByCompanyIdOrderByIdDesc(companyId).stream().anyMatch(x -> "OPEN".equals(x.getStatus()))) throw new IllegalArgumentException("Close the open cycle before opening another.");
        Map<Integer, Integer> managers = people.managers(companyId);
        List<Integer> everyone = people.activeEmpIds(companyId);
        for (Integer emp : everyone) {
            if (reviews.existsByCycleIdAndEmpId(id, emp)) continue;
            Review r = new Review();
            r.setCompanyId(companyId); r.setCycleId(id); r.setEmpId(emp); r.setManagerEmpId(managers.get(emp));
            reviews.save(r);
        }
        c.setStatus("OPEN"); cycles.save(c);
        try { notifications.sendInAppOnly(companyId, everyone, "REVIEW", "The " + c.getName() + " review is open. Write your self-review by " + c.getEndDate() + "."); } catch (RuntimeException ignored) { /* notice is best effort */ }
        return c;
    }

    @Transactional
    public ReviewCycle close(Long companyId, Long id) {
        ReviewCycle c = cycle(companyId, id);
        if (!"OPEN".equals(c.getStatus())) throw new IllegalArgumentException("Only an open cycle can be closed.");
        c.setStatus("CLOSED");
        return cycles.save(c);
    }

    private ReviewCycle cycle(Long companyId, Long id) { return cycles.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That review cycle no longer exists.")); }
    private Review review(Long companyId, Long id) { return reviews.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That review no longer exists.")); }
    private void requireOpen(Long companyId, Review r) { if (!"OPEN".equals(cycle(companyId, r.getCycleId()).getStatus())) throw new IllegalArgumentException("This review cycle is closed."); }

    // ---- writing ----
    @Transactional
    public Review saveSelf(Long companyId, Long id, int me, Integer rating, String text, boolean submit) {
        Review r = review(companyId, id);
        if (r.getEmpId() != me) throw new AccessDeniedException("This is not your review.");
        requireOpen(companyId, r);
        if (r.isSelfSubmitted()) throw new IllegalArgumentException("You have already submitted your self-review.");
        if (submit) { r.setSelfRating(rating(rating)); r.setSelfText(clean(text, 10, 2000, "Your self-review")); r.setSelfSubmitted(true); }
        else { r.setSelfRating(rating == null ? null : rating(rating)); r.setSelfText(text == null || text.isBlank() ? null : clean(text, 1, 2000, "Your self-review")); }
        r.setUpdatedAt(LocalDateTime.now());
        return reviews.save(r);
    }

    private void requireReviewer(Review r, int me, boolean admin) {
        if (r.getEmpId() == me && !admin) throw new AccessDeniedException("You can't write your own manager review.");
        if (!admin && !Integer.valueOf(me).equals(r.getManagerEmpId())) throw new AccessDeniedException("Only their manager or an admin can write this.");
    }

    @Transactional
    public Review saveManager(Long companyId, Long id, int me, boolean admin, Integer rating, String text, boolean submit) {
        Review r = review(companyId, id);
        requireReviewer(r, me, admin);
        requireOpen(companyId, r);
        if (r.isShared()) throw new IllegalArgumentException("This review has been shared and can't be changed.");
        if (submit) { r.setManagerRating(rating(rating)); r.setManagerText(clean(text, 10, 2000, "The manager review")); r.setManagerSubmitted(true); }
        else { r.setManagerRating(rating == null ? null : rating(rating)); r.setManagerText(text == null || text.isBlank() ? null : clean(text, 1, 2000, "The manager review")); }
        r.setUpdatedAt(LocalDateTime.now());
        return reviews.save(r);
    }

    @Transactional
    public Review share(Long companyId, Long id, int me, boolean admin) {
        Review r = review(companyId, id);
        requireReviewer(r, me, admin);
        if (!r.isManagerSubmitted()) throw new IllegalArgumentException("Submit the manager review before sharing it.");
        r.setShared(true); r.setUpdatedAt(LocalDateTime.now());
        reviews.save(r);
        try { notifications.sendInAppOnly(companyId, List.of(r.getEmpId()), "REVIEW", "Your manager has shared your review."); } catch (RuntimeException ignored) { /* best effort */ }
        return r;
    }

    // ---- reading ----
    public List<Map<String, Object>> listCycles(Long companyId) {
        return cycles.findByCompanyIdOrderByIdDesc(companyId).stream().map(c -> {
            List<Review> rs = reviews.findByCompanyIdAndCycleIdOrderByIdAsc(companyId, c.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId()); m.put("name", c.getName()); m.put("startDate", c.getStartDate().toString()); m.put("endDate", c.getEndDate().toString()); m.put("status", c.getStatus());
            m.put("reviews", rs.size()); m.put("selfDone", rs.stream().filter(Review::isSelfSubmitted).count()); m.put("managerDone", rs.stream().filter(Review::isManagerSubmitted).count()); m.put("shared", rs.stream().filter(Review::isShared).count());
            return m;
        }).toList();
    }

    /** viewer: "self" hides the manager's side until shared; "manager" and admins see all. */
    private Map<String, Object> view(Review r, ReviewCycle c, Map<Integer, String> names, boolean asSubject) {
        boolean showManager = !asSubject || r.isShared();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId()); m.put("cycleId", c.getId()); m.put("cycleName", c.getName()); m.put("cycleStatus", c.getStatus()); m.put("dueDate", c.getEndDate().toString());
        m.put("empId", r.getEmpId()); m.put("person", names.getOrDefault(r.getEmpId(), "Former member"));
        m.put("managerEmpId", r.getManagerEmpId()); m.put("manager", r.getManagerEmpId() == null ? null : names.getOrDefault(r.getManagerEmpId(), "Former member"));
        m.put("selfRating", r.getSelfRating()); m.put("selfText", r.getSelfText()); m.put("selfSubmitted", r.isSelfSubmitted());
        m.put("managerSubmitted", asSubject ? r.isShared() : r.isManagerSubmitted()); m.put("shared", r.isShared());
        m.put("managerRating", showManager ? r.getManagerRating() : null); m.put("managerText", showManager ? r.getManagerText() : null);
        return m;
    }

    private Map<Integer, String> namesFor(Long companyId, Collection<Review> rs) {
        Set<Integer> ids = new HashSet<>();
        for (Review r : rs) { ids.add(r.getEmpId()); if (r.getManagerEmpId() != null) ids.add(r.getManagerEmpId()); }
        return people.names(companyId, ids);
    }

    public List<Map<String, Object>> mine(Long companyId, int me) {
        List<Review> rs = reviews.findByCompanyIdAndEmpIdOrderByIdDesc(companyId, me);
        Map<Long, ReviewCycle> cs = cycles.findByCompanyIdOrderByIdDesc(companyId).stream().collect(Collectors.toMap(ReviewCycle::getId, c -> c));
        Map<Integer, String> names = namesFor(companyId, rs);
        return rs.stream().filter(r -> cs.containsKey(r.getCycleId())).map(r -> view(r, cs.get(r.getCycleId()), names, true)).toList();
    }

    /** Reviews a manager writes (their reports); admins see everyone's in the chosen cycle. */
    public List<Map<String, Object>> team(Long companyId, int me, boolean admin, Long cycleId) {
        List<Review> rs = admin && cycleId != null ? reviews.findByCompanyIdAndCycleIdOrderByIdAsc(companyId, cycleId)
                : reviews.findByCompanyIdAndManagerEmpIdOrderByIdDesc(companyId, me).stream().filter(r -> cycleId == null || cycleId.equals(r.getCycleId())).toList();
        Map<Long, ReviewCycle> cs = cycles.findByCompanyIdOrderByIdDesc(companyId).stream().collect(Collectors.toMap(ReviewCycle::getId, c -> c));
        Map<Integer, String> names = namesFor(companyId, rs);
        return rs.stream().filter(r -> cs.containsKey(r.getCycleId()) && r.getEmpId() != me).map(r -> view(r, cs.get(r.getCycleId()), names, false)).toList();
    }
}
