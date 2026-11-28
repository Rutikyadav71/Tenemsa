package com.tenemsa.platform.helpdesk.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.helpdesk.model.Asset;
import com.tenemsa.platform.helpdesk.model.Ticket;
import com.tenemsa.platform.helpdesk.model.TicketComment;
import com.tenemsa.platform.helpdesk.service.AssetService;
import com.tenemsa.platform.helpdesk.service.HelpdeskService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Helpdesk tickets (everyone raises and follows their own; admins and HR work the queue) and the asset register (admins and HR manage, everyone sees their own). */
@RestController
@RequestMapping("/api")
public class HelpdeskController {

    private static final String AGENT = "hasAnyAuthority('company:manage','user:update')";

    private final HelpdeskService desk; private final AssetService assets; private final AuthContext auth; private final UserRepository users; private final AuditService audit;

    public HelpdeskController(HelpdeskService desk, AssetService assets, AuthContext auth, UserRepository users, AuditService audit) {
        this.desk = desk; this.assets = assets; this.auth = auth; this.users = users; this.audit = audit;
    }

    private Long company() { return auth.currentCompanyId(); }
    private boolean agent() { return auth.hasAuthority("company:manage") || auth.hasAuthority("user:update"); }
    private int me() {
        Integer id = users.findByEmailAndCompanyId(auth.currentEmail(), company()).map(u -> u.getEmpId()).orElse(null);
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }

    // ---- tickets ----
    public record TicketRequest(String category, String subject, String body, String priority) {}

    @PostMapping("/helpdesk/tickets")
    public ResponseEntity<?> create(@RequestBody TicketRequest r) { Ticket t = desk.create(company(), me(), r.category(), r.subject(), r.body(), r.priority()); return ResponseEntity.status(201).body(Map.of("id", t.getId())); }

    @GetMapping("/helpdesk/tickets")
    public List<Map<String, Object>> tickets(@RequestParam(defaultValue = "mine") String scope, @RequestParam(required = false) String status, @RequestParam(required = false) String q) {
        return desk.list(company(), me(), agent(), "all".equals(scope), status, q);
    }

    @GetMapping("/helpdesk/tickets/{id}")
    public Map<String, Object> ticket(@PathVariable Long id) { return desk.detail(company(), id, me(), agent()); }

    public record CommentRequest(String body, Boolean internal) {}
    @PostMapping("/helpdesk/tickets/{id}/comments")
    public ResponseEntity<?> comment(@PathVariable Long id, @RequestBody CommentRequest r) {
        TicketComment c = desk.comment(company(), id, me(), agent(), r.body(), Boolean.TRUE.equals(r.internal()));
        return ResponseEntity.status(201).body(Map.of("id", c.getId()));
    }

    @PreAuthorize(AGENT)
    @PutMapping("/helpdesk/tickets/{id}")
    public Map<String, Object> update(@PathVariable Long id, @RequestBody HelpdeskService.UpdateInput in) { desk.update(company(), id, in); return desk.detail(company(), id, me(), true); }

    public record ActionRequest(String action) {}
    @PostMapping("/helpdesk/tickets/{id}/requester-action")
    public Map<String, Object> requesterAction(@PathVariable Long id, @RequestBody ActionRequest r) { desk.requesterAction(company(), id, me(), r.action()); return desk.detail(company(), id, me(), agent()); }

    @PreAuthorize(AGENT)
    @GetMapping("/helpdesk/summary")
    public Map<String, Object> deskSummary() { return desk.summary(company()); }

    // ---- assets ----
    @PreAuthorize(AGENT)
    @GetMapping("/assets")
    public List<Map<String, Object>> assetList(@RequestParam(required = false) String status, @RequestParam(required = false) String q) { return assets.list(company(), status, q); }

    @GetMapping("/assets/mine")
    public List<Map<String, Object>> mine() { return assets.mine(company(), me()); }

    @PreAuthorize(AGENT)
    @GetMapping("/assets/summary")
    public Map<String, Object> assetSummary() { return assets.summary(company()); }

    @PreAuthorize(AGENT)
    @GetMapping("/assets/{id}/history")
    public List<Map<String, Object>> history(@PathVariable Long id) { return assets.historyOf(company(), id); }

    @PreAuthorize(AGENT)
    @PostMapping("/assets")
    public ResponseEntity<?> createAsset(@RequestBody AssetService.AssetInput in) {
        Asset a = assets.create(company(), me(), in);
        audit.recordCurrent(AuditAction.ASSET_CHANGED, "ASSET", String.valueOf(a.getId()), "Added asset " + a.getTag());
        return ResponseEntity.status(201).body(Map.of("id", a.getId()));
    }

    @PreAuthorize(AGENT)
    @PutMapping("/assets/{id}")
    public Map<String, Object> updateAsset(@PathVariable Long id, @RequestBody AssetService.AssetInput in) {
        Asset a = assets.update(company(), id, in);
        audit.recordCurrent(AuditAction.ASSET_CHANGED, "ASSET", String.valueOf(id), "Changed asset " + a.getTag());
        return Map.of("id", a.getId());
    }

    public record AssignRequest(Integer empId, String note) {}
    @PreAuthorize(AGENT)
    @PostMapping("/assets/{id}/assign")
    public Map<String, Object> assign(@PathVariable Long id, @RequestBody AssignRequest r) {
        Asset a = assets.assign(company(), id, me(), r.empId(), r.note());
        audit.recordCurrent(AuditAction.ASSET_CHANGED, "ASSET", String.valueOf(id), "Assigned " + a.getTag() + " to employee " + r.empId());
        return Map.of("ok", true);
    }

    public record NoteRequest(String note, String status) {}
    @PreAuthorize(AGENT)
    @PostMapping("/assets/{id}/return")
    public Map<String, Object> giveBack(@PathVariable Long id, @RequestBody(required = false) NoteRequest r) {
        Asset a = assets.returnAsset(company(), id, me(), r == null ? null : r.note());
        audit.recordCurrent(AuditAction.ASSET_CHANGED, "ASSET", String.valueOf(id), "Returned " + a.getTag());
        return Map.of("ok", true);
    }

    @PreAuthorize(AGENT)
    @PostMapping("/assets/{id}/status")
    public Map<String, Object> status(@PathVariable Long id, @RequestBody NoteRequest r) {
        Asset a = assets.setStatus(company(), id, me(), r.status(), r.note());
        audit.recordCurrent(AuditAction.ASSET_CHANGED, "ASSET", String.valueOf(id), a.getTag() + " is now " + a.getStatus());
        return Map.of("ok", true);
    }
}
