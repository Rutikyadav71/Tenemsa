package com.tenemsa.platform.performance.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.performance.model.*;
import com.tenemsa.platform.performance.service.*;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Goals, review cycles, one-to-ones and peer feedback. Everyone signed in can use their own; admin actions need company:manage. */
@RestController
@RequestMapping("/api/performance")
public class PerformanceController {

    private final GoalService goals; private final ReviewService reviews; private final OneOnOneService ones; private final PeerFeedbackService peer;
    private final AuthContext auth; private final UserRepository users; private final AuditService audit;

    public PerformanceController(GoalService goals, ReviewService reviews, OneOnOneService ones, PeerFeedbackService peer, AuthContext auth, UserRepository users, AuditService audit) {
        this.goals = goals; this.reviews = reviews; this.ones = ones; this.peer = peer; this.auth = auth; this.users = users; this.audit = audit;
    }

    private Long company() { return auth.currentCompanyId(); }
    private boolean admin() { return auth.hasAuthority("company:manage"); }
    private int me() {
        Integer id = users.findByEmailAndCompanyId(auth.currentEmail(), company()).map(u -> u.getEmpId()).orElse(null);
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }

    // ---- goals ----
    @GetMapping("/goals")
    public List<Map<String, Object>> listGoals(@RequestParam(defaultValue = "mine") String scope, @RequestParam(required = false) String period) { return goals.list(company(), me(), admin(), scope, period); }

    @GetMapping("/goals/{id}")
    public Map<String, Object> goal(@PathVariable Long id) { return goals.detail(company(), id, me(), admin()); }

    @PostMapping("/goals")
    public ResponseEntity<?> createGoal(@RequestBody GoalService.GoalInput in) {
        Goal g = goals.create(company(), me(), in);
        return ResponseEntity.status(201).body(goals.detail(company(), g.getId(), me(), admin()));
    }

    @PutMapping("/goals/{id}")
    public Map<String, Object> updateGoal(@PathVariable Long id, @RequestBody GoalService.GoalInput in) { goals.update(company(), id, me(), admin(), in); return goals.detail(company(), id, me(), admin()); }

    @DeleteMapping("/goals/{id}")
    public Map<String, Object> deleteGoal(@PathVariable Long id) { goals.delete(company(), id, me(), admin()); return Map.of("ok", true); }

    @PostMapping("/goals/{id}/key-results")
    public Map<String, Object> addKr(@PathVariable Long id, @RequestBody GoalService.KrInput in) { goals.addKeyResult(company(), id, me(), admin(), in); return goals.detail(company(), id, me(), admin()); }

    public record ValueRequest(Double value) {}
    @PutMapping("/key-results/{id}")
    public Map<String, Object> setKr(@PathVariable Long id, @RequestBody ValueRequest r) { Goal g = goals.setKeyResultValue(company(), id, me(), admin(), r.value()); return goals.detail(company(), g.getId(), me(), admin()); }

    @DeleteMapping("/key-results/{id}")
    public Map<String, Object> deleteKr(@PathVariable Long id) { Goal g = goals.deleteKeyResult(company(), id, me(), admin()); return goals.detail(company(), g.getId(), me(), admin()); }

    public record CheckinRequest(String status, Integer progress, String note) {}
    @PostMapping("/goals/{id}/checkins")
    public Map<String, Object> checkin(@PathVariable Long id, @RequestBody CheckinRequest r) { goals.checkin(company(), id, me(), admin(), r.status(), r.progress(), r.note()); return goals.detail(company(), id, me(), admin()); }

    // ---- review cycles ----
    @GetMapping("/cycles")
    public List<Map<String, Object>> cycles() { return reviews.listCycles(company()); }

    public record CycleRequest(String name, String startDate, String endDate) {}
    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/cycles")
    public ResponseEntity<?> createCycle(@RequestBody CycleRequest r) {
        ReviewCycle c = reviews.createCycle(company(), r.name(), r.startDate(), r.endDate());
        audit.recordCurrent(AuditAction.REVIEW_CYCLE_CHANGED, "REVIEW_CYCLE", String.valueOf(c.getId()), "Created review cycle " + c.getName());
        return ResponseEntity.status(201).body(Map.of("id", c.getId()));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/cycles/{id}/open")
    public Map<String, Object> open(@PathVariable Long id) {
        ReviewCycle c = reviews.open(company(), id);
        audit.recordCurrent(AuditAction.REVIEW_CYCLE_CHANGED, "REVIEW_CYCLE", String.valueOf(id), "Opened review cycle " + c.getName());
        return Map.of("status", c.getStatus());
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/cycles/{id}/close")
    public Map<String, Object> close(@PathVariable Long id) {
        ReviewCycle c = reviews.close(company(), id);
        audit.recordCurrent(AuditAction.REVIEW_CYCLE_CHANGED, "REVIEW_CYCLE", String.valueOf(id), "Closed review cycle " + c.getName());
        return Map.of("status", c.getStatus());
    }

    // ---- reviews ----
    @GetMapping("/reviews/mine")
    public List<Map<String, Object>> myReviews() { return reviews.mine(company(), me()); }

    @GetMapping("/reviews/team")
    public List<Map<String, Object>> teamReviews(@RequestParam(required = false) Long cycleId) { return reviews.team(company(), me(), admin(), cycleId); }

    public record ReviewRequest(Integer rating, String text, Boolean submit) {}
    @PutMapping("/reviews/{id}/self")
    public Map<String, Object> self(@PathVariable Long id, @RequestBody ReviewRequest r) { reviews.saveSelf(company(), id, me(), r.rating(), r.text(), Boolean.TRUE.equals(r.submit())); return Map.of("ok", true); }

    @PutMapping("/reviews/{id}/manager")
    public Map<String, Object> manager(@PathVariable Long id, @RequestBody ReviewRequest r) { reviews.saveManager(company(), id, me(), admin(), r.rating(), r.text(), Boolean.TRUE.equals(r.submit())); return Map.of("ok", true); }

    @PostMapping("/reviews/{id}/share")
    public Map<String, Object> share(@PathVariable Long id) { reviews.share(company(), id, me(), admin()); return Map.of("ok", true); }

    // ---- one-to-ones ----
    @GetMapping("/one-on-ones")
    public List<Map<String, Object>> meetings() { return ones.mine(company(), me()); }

    public record MeetingRequest(Integer withEmpId, String date) {}
    @PostMapping("/one-on-ones")
    public ResponseEntity<?> schedule(@RequestBody MeetingRequest r) { OneOnOne m = ones.schedule(company(), me(), r.withEmpId(), r.date()); return ResponseEntity.status(201).body(Map.of("id", m.getId())); }

    public record NotesRequest(String notes) {}
    @PutMapping("/one-on-ones/{id}/notes")
    public Map<String, Object> notes(@PathVariable Long id, @RequestBody NotesRequest r) { ones.saveNotes(company(), id, me(), r.notes()); return Map.of("ok", true); }

    public record ItemRequest(String kind, String body) {}
    @PostMapping("/one-on-ones/{id}/items")
    public ResponseEntity<?> addItem(@PathVariable Long id, @RequestBody ItemRequest r) { OneOnOneItem i = ones.addItem(company(), id, me(), r.kind(), r.body()); return ResponseEntity.status(201).body(Map.of("id", i.getId())); }

    public record DoneRequest(Boolean done) {}
    @PutMapping("/one-on-ones/items/{id}")
    public Map<String, Object> tick(@PathVariable Long id, @RequestBody DoneRequest r) { ones.setDone(company(), id, me(), r.done() == null || r.done()); return Map.of("ok", true); }

    @DeleteMapping("/one-on-ones/items/{id}")
    public Map<String, Object> deleteItem(@PathVariable Long id) { ones.deleteItem(company(), id, me()); return Map.of("ok", true); }

    // ---- peer feedback ----
    public record FeedbackRequest(Integer toEmpId, String kind, String message, Boolean anonymous) {}
    @PostMapping("/peer-feedback")
    public ResponseEntity<?> give(@RequestBody FeedbackRequest r) { PeerFeedback f = peer.give(company(), me(), r.toEmpId(), r.kind(), r.message(), Boolean.TRUE.equals(r.anonymous())); return ResponseEntity.status(201).body(Map.of("id", f.getId())); }

    @GetMapping("/peer-feedback/received") public List<Map<String, Object>> received() { return peer.received(company(), me()); }
    @GetMapping("/peer-feedback/given") public List<Map<String, Object>> given() { return peer.given(company(), me()); }
    @GetMapping("/peer-feedback/team") public List<Map<String, Object>> team() { return peer.forTeam(company(), me()); }
}
