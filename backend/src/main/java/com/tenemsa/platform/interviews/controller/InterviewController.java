package com.tenemsa.platform.interviews.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.connections.service.ConnectionException;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.interviews.model.Interview;
import com.tenemsa.platform.interviews.service.InterviewService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Interviews. HR and admins schedule and read reports; any employee on a panel sees their own interviews and fills in a
 * scorecard. A person who is not on the panel sees nothing.
 */
@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private static final String AGENT = "hasAnyAuthority('company:manage','user:update')";
    public record RescheduleRequest(String startsAt, Integer durationMin) {}
    public record OutcomeRequest(String outcome) {}

    private final InterviewService svc; private final AuthContext auth; private final UserRepository users; private final AuditService audit;

    public InterviewController(InterviewService svc, AuthContext auth, UserRepository users, AuditService audit) { this.svc = svc; this.auth = auth; this.users = users; this.audit = audit; }

    private Long company() { return auth.currentCompanyId(); }
    private User me() {
        return users.findByEmailAndCompanyId(auth.currentEmail(), company()).orElseThrow(() -> new IllegalArgumentException("Please sign in again."));
    }
    private int meEmp() {
        Integer id = me().getEmpId();
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }
    private boolean agent() { return auth.hasAuthority("company:manage") || auth.hasAuthority("user:update"); }
    private void log(Interview i, String text) { audit.recordCurrent(AuditAction.INTERVIEW_CHANGED, "INTERVIEW", String.valueOf(i.getId()), text); }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) Long candidateId, @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "false") boolean upcoming) {
        return svc.list(company(), meEmp(), agent(), candidateId, status, upcoming);
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable Long id) { return svc.get(company(), id, meEmp(), agent()); }

    @PreAuthorize(AGENT)
    @PostMapping
    public ResponseEntity<?> schedule(@RequestBody InterviewService.ScheduleInput in) {
        Interview i = svc.schedule(company(), meEmp(), me().getId(), in);
        log(i, "Scheduled the " + i.getRoundName() + " interview");
        return ResponseEntity.status(201).body(svc.get(company(), i.getId(), meEmp(), true));
    }

    @PreAuthorize(AGENT)
    @PutMapping("/{id}/reschedule")
    public Map<String, Object> reschedule(@PathVariable Long id, @RequestBody RescheduleRequest r) {
        Interview i = svc.reschedule(company(), id, me().getId(), r.startsAt(), r.durationMin());
        log(i, "Moved the " + i.getRoundName() + " interview");
        return svc.get(company(), id, meEmp(), true);
    }

    @PreAuthorize(AGENT)
    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable Long id) {
        Interview i = svc.cancel(company(), id, me().getId());
        log(i, "Cancelled the " + i.getRoundName() + " interview");
        return svc.get(company(), id, meEmp(), true);
    }

    @PreAuthorize(AGENT)
    @PostMapping("/{id}/outcome")
    public Map<String, Object> outcome(@PathVariable Long id, @RequestBody OutcomeRequest r) {
        Interview i = svc.setOutcome(company(), id, r.outcome());
        log(i, "Marked the " + i.getRoundName() + " interview " + i.getStatus().toLowerCase());
        return svc.get(company(), id, meEmp(), true);
    }

    @PostMapping("/{id}/feedback")
    public Map<String, Object> feedback(@PathVariable Long id, @RequestBody InterviewService.FeedbackInput in) {
        svc.submitFeedback(company(), id, meEmp(), in);
        return svc.get(company(), id, meEmp(), agent());
    }

    @PreAuthorize(AGENT)
    @GetMapping("/{id}/report")
    public Map<String, Object> report(@PathVariable Long id) { return svc.report(company(), id); }

    @PreAuthorize(AGENT)
    @GetMapping("/candidate/{candidateId}/report")
    public Map<String, Object> candidateReport(@PathVariable Long candidateId) { return svc.candidateReport(company(), candidateId); }

    @ExceptionHandler(ConnectionException.class)
    public ResponseEntity<?> handle(ConnectionException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
