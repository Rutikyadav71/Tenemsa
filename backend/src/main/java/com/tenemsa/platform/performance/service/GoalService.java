package com.tenemsa.platform.performance.service;

import com.tenemsa.platform.performance.model.*;
import com.tenemsa.platform.performance.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Goals with measurable key results (OKR style). Progress is the average of the key results, or a number the owner sets when there are none.
 * The owner and admins can change a goal; the owner's manager can also check in on it.
 */
@Service
public class GoalService {

    public static final Set<String> STATUSES = Set.of("ON_TRACK", "AT_RISK", "BEHIND", "DONE");
    public static final Set<String> VISIBILITY = Set.of("COMPANY", "PRIVATE");

    public record KrInput(String title, Double startValue, Double targetValue, String unit) {}
    public record GoalInput(String title, String description, String periodLabel, String dueDate, Long parentGoalId, String visibility, String status, List<KrInput> keyResults) {}

    private final GoalRepository goals;
    private final KeyResultRepository krs;
    private final GoalCheckinRepository checkins;
    private final PeopleLookup people;

    public GoalService(GoalRepository goals, KeyResultRepository krs, GoalCheckinRepository checkins, PeopleLookup people) {
        this.goals = goals; this.krs = krs; this.checkins = checkins; this.people = people;
    }

    public static String currentPeriod() { LocalDate d = LocalDate.now(); return d.getYear() + "-Q" + ((d.getMonthValue() - 1) / 3 + 1); }

    private static String text(String s, int min, int max, String what) {
        String t = s == null ? "" : s.trim().replaceAll("[ \\t]+", " ");
        if (t.length() < min || t.length() > max) throw new IllegalArgumentException(what + " needs " + min + " to " + max + " characters.");
        return t;
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid due date."); }
    }

    private boolean canSee(Goal g, int me, boolean admin, Long companyId) {
        return admin || g.getOwnerEmpId() == me || "COMPANY".equals(g.getVisibility()) || people.isManagerOf(companyId, me, g.getOwnerEmpId());
    }
    private boolean canEdit(Goal g, int me, boolean admin) { return admin || g.getOwnerEmpId() == me; }
    private boolean canCheckin(Goal g, int me, boolean admin, Long companyId) { return canEdit(g, me, admin) || people.isManagerOf(companyId, me, g.getOwnerEmpId()); }

    private Goal load(Long companyId, Long id, int me, boolean admin) {
        Goal g = goals.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That goal no longer exists."));
        if (!canSee(g, me, admin, companyId)) throw new AccessDeniedException("You can't see that goal.");
        return g;
    }

    private static double krPercent(KeyResult k) {
        double span = k.getTargetValue() - k.getStartValue();
        if (span == 0) return 0;
        return Math.max(0, Math.min(1, (k.getCurrentValue() - k.getStartValue()) / span)) * 100;
    }

    private void recompute(Goal g) {
        List<KeyResult> list = krs.findByCompanyIdAndGoalIdInOrderBySortOrderAscIdAsc(g.getCompanyId(), List.of(g.getId()));
        if (!list.isEmpty()) g.setProgress((int) Math.round(list.stream().mapToDouble(GoalService::krPercent).average().orElse(0)));
        g.setUpdatedAt(LocalDateTime.now());
        goals.save(g);
    }

    private void applyKeyResults(Goal g, List<KrInput> in, int startOrder) {
        if (in == null) return;
        if (in.size() > 8) throw new IllegalArgumentException("A goal can have up to 8 key results.");
        int order = startOrder;
        for (KrInput k : in) {
            KeyResult r = new KeyResult();
            r.setGoalId(g.getId()); r.setCompanyId(g.getCompanyId()); r.setTitle(text(k.title(), 3, 160, "A key result title"));
            double a = k.startValue() == null ? 0 : k.startValue(), b = k.targetValue() == null ? 100 : k.targetValue();
            if (a == b) throw new IllegalArgumentException("A key result's start and target must differ.");
            r.setStartValue(a); r.setTargetValue(b); r.setCurrentValue(a);
            String u = k.unit() == null ? "" : k.unit().trim();
            if (u.length() > 20) throw new IllegalArgumentException("Keep the unit under 20 characters.");
            r.setUnit(u.isEmpty() ? null : u); r.setSortOrder(order++);
            krs.save(r);
        }
    }

    @Transactional
    public Goal create(Long companyId, int me, GoalInput in) {
        Goal g = new Goal();
        g.setCompanyId(companyId); g.setOwnerEmpId(me);
        g.setTitle(text(in.title(), 3, 160, "The goal title"));
        g.setDescription(in.description() == null || in.description().isBlank() ? null : text(in.description(), 1, 1000, "The description"));
        String period = in.periodLabel() == null || in.periodLabel().isBlank() ? currentPeriod() : in.periodLabel().trim().toUpperCase();
        if (!period.matches("\\d{4}-(Q[1-4]|H[12]|FY)")) throw new IllegalArgumentException("Use a period like 2026-Q4, 2026-H1 or 2026-FY.");
        g.setPeriodLabel(period);
        g.setDueDate(parseDate(in.dueDate()));
        String vis = in.visibility() == null ? "COMPANY" : in.visibility().toUpperCase();
        if (!VISIBILITY.contains(vis)) throw new IllegalArgumentException("Choose who can see this goal.");
        g.setVisibility(vis); g.setStatus("ON_TRACK"); g.setProgress(0);
        if (in.parentGoalId() != null) {
            Goal parent = goals.findByIdAndCompanyId(in.parentGoalId(), companyId).orElseThrow(() -> new IllegalArgumentException("The goal you are linking to no longer exists."));
            g.setParentGoalId(parent.getId());
        }
        g = goals.save(g);
        applyKeyResults(g, in.keyResults(), 0);
        return g;
    }

    @Transactional
    public Goal update(Long companyId, Long id, int me, boolean admin, GoalInput in) {
        Goal g = load(companyId, id, me, admin);
        if (!canEdit(g, me, admin)) throw new AccessDeniedException("Only the owner or an admin can change this goal.");
        if (in.title() != null) g.setTitle(text(in.title(), 3, 160, "The goal title"));
        if (in.description() != null) g.setDescription(in.description().isBlank() ? null : text(in.description(), 1, 1000, "The description"));
        if (in.dueDate() != null) g.setDueDate(parseDate(in.dueDate()));
        if (in.visibility() != null) { String v = in.visibility().toUpperCase(); if (!VISIBILITY.contains(v)) throw new IllegalArgumentException("Choose who can see this goal."); g.setVisibility(v); }
        if (in.status() != null) { String s = in.status().toUpperCase(); if (!STATUSES.contains(s)) throw new IllegalArgumentException("Choose a valid status."); g.setStatus(s); }
        g.setUpdatedAt(LocalDateTime.now());
        return goals.save(g);
    }

    @Transactional
    public void delete(Long companyId, Long id, int me, boolean admin) {
        Goal g = load(companyId, id, me, admin);
        if (!canEdit(g, me, admin)) throw new AccessDeniedException("Only the owner or an admin can delete this goal.");
        for (Goal child : goals.findByCompanyIdOrderByIdDesc(companyId)) if (id.equals(child.getParentGoalId())) { child.setParentGoalId(null); goals.save(child); }
        krs.deleteByGoalId(id); checkins.deleteByGoalId(id); goals.delete(g);
    }

    @Transactional
    public Goal addKeyResult(Long companyId, Long goalId, int me, boolean admin, KrInput in) {
        Goal g = load(companyId, goalId, me, admin);
        if (!canEdit(g, me, admin)) throw new AccessDeniedException("Only the owner or an admin can change this goal.");
        int existing = krs.findByCompanyIdAndGoalIdInOrderBySortOrderAscIdAsc(companyId, List.of(goalId)).size();
        if (existing >= 8) throw new IllegalArgumentException("A goal can have up to 8 key results.");
        applyKeyResults(g, List.of(in), existing);
        recompute(g);
        return g;
    }

    @Transactional
    public Goal setKeyResultValue(Long companyId, Long krId, int me, boolean admin, Double value) {
        KeyResult k = krs.findByIdAndCompanyId(krId, companyId).orElseThrow(() -> new IllegalArgumentException("That key result no longer exists."));
        Goal g = load(companyId, k.getGoalId(), me, admin);
        if (!canCheckin(g, me, admin, companyId)) throw new AccessDeniedException("You can't update this goal.");
        if (value == null || value.isNaN() || value.isInfinite()) throw new IllegalArgumentException("Enter a number.");
        k.setCurrentValue(value); krs.save(k);
        recompute(g);
        return g;
    }

    @Transactional
    public Goal deleteKeyResult(Long companyId, Long krId, int me, boolean admin) {
        KeyResult k = krs.findByIdAndCompanyId(krId, companyId).orElseThrow(() -> new IllegalArgumentException("That key result no longer exists."));
        Goal g = load(companyId, k.getGoalId(), me, admin);
        if (!canEdit(g, me, admin)) throw new AccessDeniedException("Only the owner or an admin can change this goal.");
        krs.delete(k);
        recompute(g);
        return g;
    }

    /** A short dated update with the current status; with no key results it also sets the progress. */
    @Transactional
    public Goal checkin(Long companyId, Long goalId, int me, boolean admin, String status, Integer progress, String note) {
        Goal g = load(companyId, goalId, me, admin);
        if (!canCheckin(g, me, admin, companyId)) throw new AccessDeniedException("You can't update this goal.");
        String s = status == null || status.isBlank() ? g.getStatus() : status.toUpperCase();
        if (!STATUSES.contains(s)) throw new IllegalArgumentException("Choose a valid status.");
        String n = note == null ? "" : note.trim();
        if (n.length() > 500) throw new IllegalArgumentException("Keep the note under 500 characters.");
        boolean hasKr = !krs.findByCompanyIdAndGoalIdInOrderBySortOrderAscIdAsc(companyId, List.of(goalId)).isEmpty();
        if (progress != null && !hasKr) {
            if (progress < 0 || progress > 100) throw new IllegalArgumentException("Progress is between 0 and 100.");
            g.setProgress(progress);
        }
        if ("DONE".equals(s) && !hasKr) g.setProgress(100);
        g.setStatus(s); g.setUpdatedAt(LocalDateTime.now());
        goals.save(g);
        GoalCheckin c = new GoalCheckin();
        c.setGoalId(goalId); c.setCompanyId(companyId); c.setAuthorEmpId(me); c.setStatus(s); c.setProgress(g.getProgress()); c.setNote(n.isEmpty() ? null : n);
        checkins.save(c);
        return g;
    }

    // ---- views ----

    /** scope: mine, team (direct reports) or company (everything this person may see). */
    public List<Map<String, Object>> list(Long companyId, int me, boolean admin, String scope, String period) {
        Set<Integer> reports = "team".equals(scope) ? people.directReports(companyId, me) : Set.of();
        List<Goal> list = goals.findByCompanyIdOrderByIdDesc(companyId).stream().filter(g -> period == null || period.isBlank() || period.equalsIgnoreCase(g.getPeriodLabel()))
                .filter(g -> switch (scope == null ? "mine" : scope) {
                    case "team" -> reports.contains(g.getOwnerEmpId()) && canSee(g, me, admin, companyId);
                    case "company" -> canSee(g, me, admin, companyId);
                    default -> g.getOwnerEmpId() == me;
                }).toList();
        return views(companyId, list, false);
    }

    public Map<String, Object> detail(Long companyId, Long id, int me, boolean admin) {
        Goal g = load(companyId, id, me, admin);
        Map<String, Object> m = views(companyId, List.of(g), true).get(0);
        m.put("canEdit", canEdit(g, me, admin)); m.put("canCheckin", canCheckin(g, me, admin, companyId));
        return m;
    }

    private List<Map<String, Object>> views(Long companyId, List<Goal> list, boolean withHistory) {
        if (list.isEmpty()) return new ArrayList<>();
        Map<Long, List<KeyResult>> byGoal = krs.findByCompanyIdAndGoalIdInOrderBySortOrderAscIdAsc(companyId, list.stream().map(Goal::getId).toList()).stream().collect(Collectors.groupingBy(KeyResult::getGoalId));
        Map<Integer, String> names = people.names(companyId, list.stream().map(Goal::getOwnerEmpId).collect(Collectors.toSet()));
        Map<Long, String> titles = goals.findByCompanyIdOrderByIdDesc(companyId).stream().collect(Collectors.toMap(Goal::getId, Goal::getTitle));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Goal g : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", g.getId()); m.put("title", g.getTitle()); m.put("description", g.getDescription()); m.put("period", g.getPeriodLabel());
            m.put("dueDate", g.getDueDate() == null ? null : g.getDueDate().toString()); m.put("status", g.getStatus()); m.put("progress", g.getProgress());
            m.put("visibility", g.getVisibility()); m.put("ownerEmpId", g.getOwnerEmpId()); m.put("ownerName", names.getOrDefault(g.getOwnerEmpId(), "Former member"));
            m.put("parentGoalId", g.getParentGoalId()); m.put("parentTitle", g.getParentGoalId() == null ? null : titles.get(g.getParentGoalId()));
            List<Map<String, Object>> rows = new ArrayList<>();
            for (KeyResult k : byGoal.getOrDefault(g.getId(), List.of())) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("id", k.getId()); r.put("title", k.getTitle()); r.put("start", k.getStartValue()); r.put("target", k.getTargetValue()); r.put("current", k.getCurrentValue());
                r.put("unit", k.getUnit()); r.put("percent", Math.round(krPercent(k)));
                rows.add(r);
            }
            m.put("keyResults", rows);
            if (withHistory) {
                List<GoalCheckin> hist = checkins.findTop30ByCompanyIdAndGoalIdOrderByIdDesc(companyId, g.getId());
                Map<Integer, String> an = people.names(companyId, hist.stream().map(GoalCheckin::getAuthorEmpId).collect(Collectors.toSet()));
                m.put("checkins", hist.stream().map(c -> {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("id", c.getId()); x.put("status", c.getStatus()); x.put("progress", c.getProgress()); x.put("note", c.getNote());
                    x.put("author", an.getOrDefault(c.getAuthorEmpId(), "Former member")); x.put("at", c.getCreatedAt().toString());
                    return x;
                }).toList());
            }
            out.add(m);
        }
        return out;
    }
}
