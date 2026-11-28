package com.tenemsa.platform.project.controller;

import com.tenemsa.platform.project.dto.PersonResponse;
import com.tenemsa.platform.project.dto.ProjectRequest;
import com.tenemsa.platform.project.dto.ProjectResponse;
import com.tenemsa.platform.project.dto.ProjectUpdateRequest;
import com.tenemsa.platform.project.issue.dto.IssueRequest;
import com.tenemsa.platform.project.issue.dto.IssueResponse;
import com.tenemsa.platform.project.issue.model.IssueStatus;
import com.tenemsa.platform.project.issue.service.IssueService;
import com.tenemsa.platform.project.service.ProjectService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Projects and the issues inside them. Everything is scoped to the caller's company (see ProjectService). */
@Tag(name = "Projects", description = "Company-scoped projects and their issues")
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    @Autowired private ProjectService projectService;
    @Autowired private IssueService issueService;

    @PreAuthorize("hasAuthority('project:view')")
    @GetMapping
    public List<ProjectResponse> list() {
        return projectService.list();
    }

    /** Names for assignee dropdowns; open to everyone who can see projects. */
    @PreAuthorize("hasAuthority('project:view')")
    @GetMapping("/people")
    public List<PersonResponse> people() {
        return projectService.people();
    }

    @PreAuthorize("hasAuthority('project:manage')")
    @PostMapping
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.create(req));
    }

    @PreAuthorize("hasAuthority('project:view')")
    @GetMapping("/{id}")
    public ProjectResponse get(@PathVariable Long id) {
        return projectService.get(id);
    }

    @PreAuthorize("hasAuthority('project:manage')")
    @PutMapping("/{id}")
    public ProjectResponse update(@PathVariable Long id, @Valid @RequestBody ProjectUpdateRequest req) {
        return projectService.update(id, req);
    }

    @PreAuthorize("hasAuthority('project:manage')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        projectService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ---- members and access (who may manage is checked in the service: a manager or the project's lead) ----
    @PreAuthorize("hasAuthority('project:view')")
    @GetMapping("/{id}/members")
    public Map<String, Object> members(@PathVariable Long id) { return projectService.members(id); }

    public record MemberRequest(Integer empId, String role) {}

    @PreAuthorize("hasAuthority('project:view')")
    @PutMapping("/{id}/members")
    public Map<String, Object> setMember(@PathVariable Long id, @RequestBody MemberRequest r) { return projectService.setMember(id, r.empId(), r.role()); }

    @PreAuthorize("hasAuthority('project:view')")
    @DeleteMapping("/{id}/members/{empId}")
    public Map<String, Object> removeMember(@PathVariable Long id, @PathVariable Integer empId) { return projectService.removeMember(id, empId); }

    public record AccessRequest(boolean membersOnly) {}

    @PreAuthorize("hasAuthority('project:view')")
    @PutMapping("/{id}/access")
    public Map<String, Object> access(@PathVariable Long id, @RequestBody AccessRequest r) { return projectService.setAccess(id, r.membersOnly()); }

    @PreAuthorize("hasAuthority('project:view')")
    @GetMapping("/{id}/issues")
    public List<IssueResponse> issues(@PathVariable Long id,
                                      @RequestParam(required = false) IssueStatus status,
                                      @RequestParam(required = false) Integer assignee,
                                      @RequestParam(required = false) String q) {
        return issueService.listForProject(id, status, assignee, q);
    }

    @PreAuthorize("hasAuthority('issue:create')")
    @PostMapping("/{id}/issues")
    public ResponseEntity<IssueResponse> createIssue(@PathVariable Long id, @Valid @RequestBody IssueRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(issueService.create(id, req));
    }
}
