package com.tenemsa.platform.project.service;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.common.ResourceNotFoundException;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.employee.service.EmployeeNameLookup;
import com.tenemsa.platform.project.dto.PersonResponse;
import com.tenemsa.platform.project.dto.ProjectRequest;
import com.tenemsa.platform.project.dto.ProjectResponse;
import com.tenemsa.platform.project.dto.ProjectUpdateRequest;
import com.tenemsa.platform.project.issue.model.IssueStatus;
import com.tenemsa.platform.project.issue.repository.IssueCommentRepository;
import com.tenemsa.platform.project.issue.repository.IssueRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.project.model.Project;
import com.tenemsa.platform.project.model.ProjectMember;
import com.tenemsa.platform.project.repository.ProjectMemberRepository;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;
import com.tenemsa.platform.project.model.ProjectStatus;
import com.tenemsa.platform.project.repository.ProjectRepository;
import com.tenemsa.platform.project.sprint.repository.SprintRepository;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Projects of ONE company. The company always comes from the caller's JWT and every
 * lookup is scoped by it, so another company's project id is simply "not found".
 */
@Service
public class ProjectService {

    @Autowired private ProjectRepository projectRepository;
    @Autowired private IssueRepository issueRepository;
    @Autowired private IssueCommentRepository commentRepository;
    @Autowired private SprintRepository sprintRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeNameLookup names;
    @Autowired private AuthContext authContext;
    @Autowired private AuditService auditService;
    @Autowired private ProjectMemberRepository memberRepository;
    @Autowired private NotificationService notificationService;

    public static final List<String> ROLES = List.of("LEAD", "MEMBER", "VIEWER");

    private Long cid() { return authContext.currentCompanyId(); }

    /** The project, or a 404 when it does not exist in the caller's company. */
    public Project require(Long id) {
        Project p = projectRepository.findByIdAndCompanyId(id, cid())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        // A members-only project does not exist for people outside it (404, not 403, so it does not reveal itself).
        if (p.isMembersOnly() && !seesAll() && roleOf(p, myEmpId()) == null) throw new ResourceNotFoundException("Project not found.");
        return p;
    }

    // ---- who may do what inside a project ------------------------------------------------

    private boolean seesAll() { return authContext.hasAuthority("company:manage"); }

    private Integer myEmpId() {
        return userRepository.findByEmailAndCompanyId(authContext.currentEmail(), cid()).map(User::getEmpId).orElse(null);
    }

    /** The person's role in the project, or null. The project's named lead counts as LEAD even without a member row. */
    private String roleOf(Project p, Integer emp) {
        if (emp == null) return null;
        Optional<ProjectMember> m = memberRepository.findByCompanyIdAndProjectIdAndEmpId(cid(), p.getId(), emp);
        if (m.isPresent()) return m.get().getRole();
        return emp.equals(p.getLeadEmpId()) ? "LEAD" : null;
    }

    /** Viewers can read a project but not change anything in it. */
    public void requireNotViewer(Project p) {
        if ("VIEWER".equals(roleOf(p, myEmpId()))) throw new AccessDeniedException("You have view-only access to this project.");
    }

    private boolean canManageMembers(Project p) {
        return seesAll() || authContext.hasAuthority("project:manage") || "LEAD".equals(roleOf(p, myEmpId()));
    }

    private void requireManager(Project p) {
        if (!canManageMembers(p)) throw new AccessDeniedException("Only a project lead or a manager can change who is in this project.");
    }

    public Map<String, Object> members(Long id) {
        Project p = require(id);
        List<ProjectMember> rows = memberRepository.findByCompanyIdAndProjectIdOrderByIdAsc(cid(), p.getId());
        List<Integer> ids = new ArrayList<>(rows.stream().map(ProjectMember::getEmpId).toList());
        boolean implicitLead = p.getLeadEmpId() != null && rows.stream().noneMatch(r -> r.getEmpId().equals(p.getLeadEmpId()));
        if (implicitLead) ids.add(p.getLeadEmpId());
        Map<Integer, String> nm = names.namesFor(cid(), ids);
        List<Map<String, Object>> list = new ArrayList<>();
        if (implicitLead) list.add(Map.of("empId", p.getLeadEmpId(), "name", nm.getOrDefault(p.getLeadEmpId(), "Employee " + p.getLeadEmpId()), "role", "LEAD", "implicit", true));
        for (ProjectMember m : rows) list.add(Map.of("empId", m.getEmpId(), "name", nm.getOrDefault(m.getEmpId(), "Former member"), "role", m.getRole(), "implicit", false));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("membersOnly", p.isMembersOnly()); out.put("myRole", roleOf(p, myEmpId())); out.put("canManage", canManageMembers(p)); out.put("members", list);
        return out;
    }

    @Transactional
    public Map<String, Object> setMember(Long id, Integer empId, String role) {
        Project p = require(id);
        requireManager(p);
        String r = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!ROLES.contains(r)) throw new IllegalArgumentException("Choose a role: lead, member or viewer.");
        if (empId == null) throw new IllegalArgumentException("Choose a person.");
        names.requireExistsIfGiven(cid(), empId, "Employee");
        Optional<ProjectMember> existing = memberRepository.findByCompanyIdAndProjectIdAndEmpId(cid(), p.getId(), empId);
        ProjectMember m = existing.orElseGet(ProjectMember::new);
        m.setCompanyId(cid()); m.setProjectId(p.getId()); m.setEmpId(empId); m.setRole(r);
        if (existing.isEmpty()) m.setAddedByEmpId(myEmpId());
        memberRepository.save(m);
        if (existing.isEmpty()) {
            try { notificationService.sendInAppOnly(cid(), List.of(empId), "PROJECT", "You were added to project " + p.getProjectKey() + " as " + r.toLowerCase(Locale.ROOT) + "."); } catch (RuntimeException ignored) { /* the change matters more than the notice */ }
        }
        auditService.recordCurrent(AuditAction.PROJECT_UPDATED, "PROJECT", String.valueOf(p.getId()), "Set employee " + empId + " as " + r + " in " + p.getProjectKey());
        return members(id);
    }

    @Transactional
    public Map<String, Object> removeMember(Long id, Integer empId) {
        Project p = require(id);
        requireManager(p);
        memberRepository.findByCompanyIdAndProjectIdAndEmpId(cid(), p.getId(), empId).ifPresent(memberRepository::delete);
        auditService.recordCurrent(AuditAction.PROJECT_UPDATED, "PROJECT", String.valueOf(p.getId()), "Removed employee " + empId + " from " + p.getProjectKey());
        if (p.isMembersOnly() && !seesAll() && roleOf(p, myEmpId()) == null) return Map.of("membersOnly", true, "myRole", "", "canManage", false, "members", List.of());   // removed yourself
        return members(id);
    }

    /** Turn "members only" on or off. A manager who is not yet a member is made a LEAD so they do not lock themselves out. */
    @Transactional
    public Map<String, Object> setAccess(Long id, boolean membersOnly) {
        Project p = require(id);
        requireManager(p);
        if (membersOnly && !seesAll() && roleOf(p, myEmpId()) == null && myEmpId() != null) {
            ProjectMember m = new ProjectMember();
            m.setCompanyId(cid()); m.setProjectId(p.getId()); m.setEmpId(myEmpId()); m.setRole("LEAD"); m.setAddedByEmpId(myEmpId());
            memberRepository.save(m);
        }
        p.setMembersOnly(membersOnly);
        projectRepository.save(p);
        auditService.recordCurrent(AuditAction.PROJECT_UPDATED, "PROJECT", String.valueOf(p.getId()), p.getProjectKey() + (membersOnly ? " is now members only" : " is now open to the whole company"));
        return members(id);
    }

    public List<ProjectResponse> list() {
        Long companyId = cid();
        List<Project> all = visible(projectRepository.findByCompanyIdOrderByNameAsc(companyId));
        Map<Long, long[]> counts = new HashMap<>(); // projectId -> [total, done]
        for (Object[] row : issueRepository.countByProjectAndStatus(companyId)) {
            long[] c = counts.computeIfAbsent((Long) row[0], k -> new long[2]);
            long n = ((Number) row[2]).longValue();
            c[0] += n;
            if (row[1] == IssueStatus.DONE) c[1] += n;
        }
        Map<Integer, String> leadNames = names.namesFor(companyId, all.stream().map(Project::getLeadEmpId).toList());
        return all.stream().map(p -> {
            long[] c = counts.getOrDefault(p.getId(), new long[2]);
            String lead = p.getLeadEmpId() == null ? null : leadNames.get(p.getLeadEmpId());
            return ProjectResponse.from(p, lead, c[0], c[1]);
        }).toList();
    }

    private List<Project> visible(List<Project> all) {
        if (seesAll()) return all;
        Integer me = myEmpId();
        Set<Long> mine = new HashSet<>();
        if (me != null) memberRepository.findByCompanyIdAndEmpId(cid(), me).forEach(m -> mine.add(m.getProjectId()));
        return all.stream().filter(p -> !p.isMembersOnly() || mine.contains(p.getId()) || (me != null && me.equals(p.getLeadEmpId()))).toList();
    }

    /** Everyone in the caller's company who has an employee number, for assignee pickers. */
    public List<PersonResponse> people() {
        return userRepository.findAllByCompanyId(cid()).stream()
                .filter(u -> u.getEmpId() != null)
                .map(u -> new PersonResponse(u.getEmpId(), u.getName(), u.getRole()))
                .sorted((x, y) -> x.name().compareToIgnoreCase(y.name()))
                .toList();
    }

    public ProjectResponse get(Long id) {
        Project p = require(id);
        long total = 0, done = 0;
        for (Object[] row : issueRepository.countByProjectAndStatus(cid())) {
            if (!p.getId().equals(row[0])) continue;
            long n = ((Number) row[2]).longValue();
            total += n;
            if (row[1] == IssueStatus.DONE) done += n;
        }
        String leadName = p.getLeadEmpId() == null ? null
                : names.namesFor(cid(), List.of(p.getLeadEmpId())).get(p.getLeadEmpId());
        return ProjectResponse.from(p, leadName, total, done);
    }

    @Transactional
    public ProjectResponse create(ProjectRequest req) {
        Long companyId = cid();
        String key = req.key().trim();
        if (projectRepository.existsByCompanyIdAndProjectKey(companyId, key)) {
            throw new IllegalArgumentException("A project with key " + key + " already exists in your company.");
        }
        names.requireExistsIfGiven(companyId, req.leadEmpId(), "Employee");

        Project p = new Project();
        p.setCompanyId(companyId);
        p.setProjectKey(key);
        p.setName(req.name().trim());
        p.setDescription(blankToNull(req.description()));
        p.setLeadEmpId(req.leadEmpId());
        p.setStatus(ProjectStatus.ACTIVE);
        userRepository.findByEmailAndCompanyId(authContext.currentEmail(), companyId)
                .map(User::getId).ifPresent(p::setCreatedBy);
        p = projectRepository.save(p);

        auditService.recordCurrent(AuditAction.PROJECT_CREATED, "PROJECT", String.valueOf(p.getId()),
                "Created project " + p.getProjectKey() + " (" + p.getName() + ")");
        return get(p.getId());
    }

    @Transactional
    public ProjectResponse update(Long id, ProjectUpdateRequest req) {
        Project p = require(id);
        names.requireExistsIfGiven(cid(), req.leadEmpId(), "Employee");
        p.setName(req.name().trim());
        p.setDescription(blankToNull(req.description()));
        p.setLeadEmpId(req.leadEmpId());
        if (req.status() != null) p.setStatus(req.status());
        projectRepository.save(p);

        auditService.recordCurrent(AuditAction.PROJECT_UPDATED, "PROJECT", String.valueOf(p.getId()),
                "Updated project " + p.getProjectKey() + " (status " + p.getStatus() + ")");
        return get(p.getId());
    }

    /** Only an archived project can be deleted; this removes its issues and comments too. */
    @Transactional
    public void delete(Long id) {
        Project p = require(id);
        if (p.getStatus() != ProjectStatus.ARCHIVED) {
            throw new IllegalArgumentException("Archive the project first; only archived projects can be deleted.");
        }
        memberRepository.deleteByCompanyIdAndProjectId(cid(), p.getId());
        commentRepository.deleteAllInProject(cid(), p.getId());
        issueRepository.deleteAllInProject(cid(), p.getId());
        sprintRepository.deleteAllInProject(cid(), p.getId()); // after the issues that point at them
        projectRepository.delete(p);
        auditService.recordCurrent(AuditAction.PROJECT_DELETED, "PROJECT", String.valueOf(id),
                "Deleted project " + p.getProjectKey() + " (" + p.getName() + ") with all its issues");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
