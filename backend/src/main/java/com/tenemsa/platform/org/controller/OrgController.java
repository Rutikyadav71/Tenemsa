package com.tenemsa.platform.org.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.org.model.Checklist;
import com.tenemsa.platform.org.model.Department;
import com.tenemsa.platform.org.service.ExitService;
import com.tenemsa.platform.org.service.OrgService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Departments, org chart and joiner/leaver checklists. Reading the chart and your own checklists is open to everyone signed in. */
@RestController
@RequestMapping("/api/org")
public class OrgController {

    private static final String MANAGE = "hasAnyAuthority('company:manage','user:update')";

    private final OrgService org;
    private final AuthContext auth;
    private final UserRepository users;
    private final AuditService audit;
    private final ExitService exitService;

    public OrgController(OrgService org, AuthContext auth, UserRepository users, AuditService audit, ExitService exitService) {
        this.org = org; this.auth = auth; this.users = users; this.audit = audit; this.exitService = exitService;
    }

    private Long company() { return auth.currentCompanyId(); }
    private User me() { return users.findByEmailAndCompanyId(auth.currentEmail(), company()).orElseThrow(() -> new IllegalArgumentException("Your account was not found.")); }
    private boolean canManage() { return auth.hasAuthority("company:manage") || auth.hasAuthority("user:update"); }

    // ---- departments ----
    @GetMapping("/departments")
    public List<Map<String, Object>> departments() { return org.listDepartments(company()); }

    public record DepartmentRequest(String name, Long headUserId) {}

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/departments")
    public ResponseEntity<?> createDepartment(@RequestBody DepartmentRequest r) {
        Department d = org.createDepartment(company(), r.name(), r.headUserId());
        audit.recordCurrent(AuditAction.ORG_CHANGED, "DEPARTMENT", String.valueOf(d.getId()), "Added department " + d.getName());
        return ResponseEntity.status(201).body(Map.of("id", d.getId(), "name", d.getName()));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/departments/{id}")
    public Map<String, Object> updateDepartment(@PathVariable Long id, @RequestBody DepartmentRequest r) {
        Department d = org.updateDepartment(company(), id, r.name(), r.headUserId());
        audit.recordCurrent(AuditAction.ORG_CHANGED, "DEPARTMENT", String.valueOf(id), "Changed department " + d.getName());
        return Map.of("id", d.getId(), "name", d.getName());
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @DeleteMapping("/departments/{id}")
    public Map<String, Object> removeDepartment(@PathVariable Long id) {
        Department d = org.removeDepartment(company(), id);
        audit.recordCurrent(AuditAction.ORG_CHANGED, "DEPARTMENT", String.valueOf(id), "Removed department " + d.getName());
        return Map.of("ok", true);
    }

    // ---- chart ----
    @GetMapping("/chart")
    public List<Map<String, Object>> chart() { return org.chart(company()); }

    // ---- templates ----
    @PreAuthorize(MANAGE)
    @GetMapping("/templates/{kind}")
    public List<OrgService.Step> template(@PathVariable String kind) { return org.template(company(), kind.toUpperCase()); }

    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/templates/{kind}")
    public List<OrgService.Step> saveTemplate(@PathVariable String kind, @RequestBody List<OrgService.Step> steps) {
        List<OrgService.Step> saved = org.saveTemplate(company(), kind.toUpperCase(), steps);
        audit.recordCurrent(AuditAction.ORG_CHANGED, "CHECKLIST_TEMPLATE", kind.toUpperCase(), "Changed the " + kind.toLowerCase() + " checklist");
        return saved;
    }

    // ---- exits ----
    public record ExitRequest(Long userId, String lastWorkingDay, String reason) {}

    @PreAuthorize(MANAGE)
    @GetMapping("/exits")
    public List<Map<String, Object>> exits() { return exitService.list(company()); }

    @PreAuthorize(MANAGE)
    @PostMapping("/exits")
    public ResponseEntity<?> planExit(@RequestBody ExitRequest r) {
        if (r.userId() == null) throw new IllegalArgumentException("Choose the person.");
        LocalDate d;
        try { d = LocalDate.parse(r.lastWorkingDay() == null ? "" : r.lastWorkingDay().trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid last working day."); }
        exitService.schedule(company(), r.userId(), d, r.reason(), me());
        return ResponseEntity.status(201).body(exitService.list(company()));
    }

    @PreAuthorize(MANAGE)
    @DeleteMapping("/exits/{userId}")
    public List<Map<String, Object>> cancelExit(@PathVariable Long userId) { exitService.cancel(company(), userId, me()); return exitService.list(company()); }

    // ---- checklists ----
    public record StartRequest(Long userId, String kind, String startDate) {}

    @PreAuthorize(MANAGE)
    @PostMapping("/checklists")
    public ResponseEntity<?> start(@RequestBody StartRequest r) {
        if (r.userId() == null) throw new IllegalArgumentException("Choose the person.");
        LocalDate d;
        try { d = r.startDate() == null || r.startDate().isBlank() ? null : LocalDate.parse(r.startDate().trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid start date."); }
        Checklist c = org.start(company(), r.userId(), r.kind() == null ? "" : r.kind().toUpperCase(), d, auth.currentEmail());
        audit.recordCurrent(AuditAction.CHECKLIST_STARTED, "CHECKLIST", String.valueOf(c.getId()), "Started " + c.getKind().toLowerCase() + " checklist for user " + c.getUserId());
        return ResponseEntity.status(201).body(org.detail(company(), c.getId()));
    }

    @PreAuthorize(MANAGE)
    @GetMapping("/checklists")
    public List<Map<String, Object>> all() { return org.listAll(company()); }

    @GetMapping("/checklists/mine")
    public List<Map<String, Object>> mine() { return org.listFor(company(), me().getId()); }

    @GetMapping("/checklists/{id}")
    public Map<String, Object> one(@PathVariable Long id) {
        Checklist c = org.find(company(), id).orElseThrow(() -> new IllegalArgumentException("That checklist no longer exists."));
        if (!canManage() && !c.getUserId().equals(me().getId())) throw new org.springframework.security.access.AccessDeniedException("Not your checklist.");
        return org.detail(company(), id);
    }

    public record DoneRequest(Boolean done) {}

    @PutMapping("/checklists/items/{itemId}")
    public Map<String, Object> tick(@PathVariable Long itemId, @RequestBody DoneRequest r) {
        return org.setDone(company(), itemId, r.done() == null || r.done(), me(), canManage());
    }
}
