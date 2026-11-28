package com.tenemsa.platform.agent.controller;

import com.tenemsa.platform.agent.service.AgentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** The approve-first agent. Admins and HR (the people who work the helpdesk queue) can ask it and decide on its suggestions. */
@RestController
@RequestMapping("/api/agent")
@PreAuthorize("hasAnyAuthority('company:manage','user:update')")
public class AgentController {

    private final AgentService agent;
    public AgentController(AgentService agent) { this.agent = agent; }

    @PostMapping("/tickets/{id}/propose")
    public ResponseEntity<Map<String, Object>> propose(@PathVariable Long id) { return ResponseEntity.status(201).body(agent.proposeForTicket(id)); }

    @PostMapping("/candidates/{id}/propose")
    public ResponseEntity<Map<String, Object>> proposeCandidate(@PathVariable Long id) { return ResponseEntity.status(201).body(agent.proposeForCandidate(id)); }

    @GetMapping("/proposals")
    public List<Map<String, Object>> list(@RequestParam(required = false) String status, @RequestParam(required = false) Long ticketId,
                                          @RequestParam(required = false) Long candidateId) { return agent.list(status, ticketId, candidateId); }

    @GetMapping("/proposals/pending-count")
    public Map<String, Object> pending() { return Map.of("count", agent.pendingCount()); }

    @GetMapping("/proposals/{id}")
    public Map<String, Object> get(@PathVariable Long id) { return agent.get(id); }

    /** accept = positions of the steps to apply (all when omitted); replyText replaces the drafted reply if the approver edited it. */
    public record ApproveRequest(List<Integer> accept, String replyText) {}

    @PostMapping("/proposals/{id}/approve")
    public Map<String, Object> approve(@PathVariable Long id, @RequestBody(required = false) ApproveRequest r) {
        return agent.approve(id, r == null ? null : r.accept(), r == null ? null : r.replyText());
    }

    public record RejectRequest(String reason) {}

    @PostMapping("/proposals/{id}/reject")
    public Map<String, Object> reject(@PathVariable Long id, @RequestBody(required = false) RejectRequest r) { return agent.reject(id, r == null ? null : r.reason()); }
}
