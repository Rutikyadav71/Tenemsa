package com.tenemsa.platform.agent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.agent.model.AgentProposal;
import com.tenemsa.platform.agent.repository.AgentProposalRepository;
import com.tenemsa.platform.ai.model.AiFeature;
import com.tenemsa.platform.ai.service.AiGateway;
import com.tenemsa.platform.ai.service.AiResult;
import com.tenemsa.platform.ai.service.PromptCatalog;
import com.tenemsa.platform.ai.service.PromptInput;
import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.helpdesk.model.Ticket;
import com.tenemsa.platform.helpdesk.repository.TicketRepository;
import com.tenemsa.platform.helpdesk.service.HelpdeskService;
import com.tenemsa.platform.performance.service.PeopleLookup;
import com.tenemsa.platform.interviews.service.InterviewService;
import com.tenemsa.platform.project.issue.dto.IssueRequest;
import com.tenemsa.platform.project.issue.dto.IssueResponse;
import com.tenemsa.platform.project.issue.model.IssuePriority;
import com.tenemsa.platform.project.issue.model.IssueType;
import com.tenemsa.platform.project.issue.service.IssueService;
import com.tenemsa.platform.project.model.Project;
import com.tenemsa.platform.project.model.ProjectStatus;
import com.tenemsa.platform.project.repository.ProjectRepository;
import com.tenemsa.platform.recruitment.model.Candidate;
import com.tenemsa.platform.recruitment.model.CandidateNote;
import com.tenemsa.platform.recruitment.model.JobOpening;
import com.tenemsa.platform.recruitment.repository.CandidateNoteRepository;
import com.tenemsa.platform.recruitment.repository.CandidateRepository;
import com.tenemsa.platform.recruitment.repository.JobOpeningRepository;
import com.tenemsa.platform.recruitment.service.RecruitmentService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * The approve-first agent. It reads a helpdesk ticket and PROPOSES steps (assign, set priority or category, reply,
 * create a project task). Every proposal is checked against real people and projects before it is stored, and nothing
 * touches the ticket until a person approves it; approval runs each step through the normal services with the
 * approver's own identity, so the agent can never do more than the approver could do by hand.
 */
@Service
public class AgentService {

    public static final String TICKET = "TICKET", CANDIDATE = "CANDIDATE";
    public static final String PENDING = "PENDING", APPROVED = "APPROVED", REJECTED = "REJECTED";
    private static final int MAX_ACTIONS = 4, PEOPLE_SHOWN = 40, PROJECTS_SHOWN = 20;
    private static final List<String> TYPES = List.of("ASSIGN", "SET_PRIORITY", "SET_CATEGORY", "REPLY", "CREATE_TASK", "MOVE_STAGE", "ADD_NOTE");

    /** One validated step. Only the fields its type uses are set. */
    public record Action(String type, Integer assigneeEmpId, String assigneeName, String priority, String category, String reply,
                         Long projectId, String projectName, String title, String description, String reason, String stage, String note) {}

    /** What the model returns; lenient on purpose, every field is checked before use. */
    public record AiOutput(String summary, List<AiAction> actions) {}
    public record AiAction(String type, Integer assigneeEmpId, String priority, String category, String reply,
                           Long projectId, String title, String description, String reason, String stage, String note) {}

    private final AiGateway gateway;
    private final PromptCatalog prompts;
    private final AgentProposalRepository proposals;
    private final TicketRepository tickets;
    private final HelpdeskService desk;
    private final IssueService issueService;
    private final ProjectRepository projects;
    private final UserRepository users;
    private final PeopleLookup people;
    private final AuthContext auth;
    private final AuditService audit;
    private final ObjectMapper json;
    private final CandidateRepository candidates;
    private final JobOpeningRepository openings;
    private final CandidateNoteRepository candidateNotes;
    private final RecruitmentService recruitment;
    private final InterviewService interviews;

    public AgentService(AiGateway gateway, PromptCatalog prompts, AgentProposalRepository proposals, TicketRepository tickets,
                        HelpdeskService desk, IssueService issueService, ProjectRepository projects, UserRepository users,
                        PeopleLookup people, AuthContext auth, AuditService audit, ObjectMapper json,
                        CandidateRepository candidates, JobOpeningRepository openings, CandidateNoteRepository candidateNotes,
                        RecruitmentService recruitment, InterviewService interviews) {
        this.gateway = gateway; this.prompts = prompts; this.proposals = proposals; this.tickets = tickets; this.desk = desk;
        this.issueService = issueService; this.projects = projects; this.users = users; this.people = people;
        this.auth = auth; this.audit = audit; this.json = json;
        this.candidates = candidates; this.openings = openings; this.candidateNotes = candidateNotes; this.recruitment = recruitment; this.interviews = interviews;
    }

    private Long cid() { return auth.currentCompanyId(); }

    private int me() {
        return users.findByEmailAndCompanyId(auth.currentEmail(), cid()).map(User::getEmpId)
                .orElseThrow(() -> new IllegalArgumentException("Your account has no employee ID."));
    }

    // ---- propose ---------------------------------------------------------------------------

    /** Not transactional on purpose: the model call can take many seconds and must not hold a database connection. */
    public Map<String, Object> proposeForTicket(Long ticketId) {
        Long company = cid();
        int requester = me();
        Ticket t = tickets.findByIdAndCompanyId(ticketId, company).orElseThrow(() -> new IllegalArgumentException("That ticket no longer exists."));
        if ("CLOSED".equals(t.getStatus()) || "RESOLVED".equals(t.getStatus())) throw new IllegalArgumentException("This ticket is already " + t.getStatus().toLowerCase() + ".");
        if (proposals.existsByCompanyIdAndSubjectTypeAndSubjectIdAndStatus(company, TICKET, ticketId, PENDING))
            throw new IllegalArgumentException("The agent already has a suggestion waiting for this ticket. Approve or reject it first.");

        List<User> handlers = new ArrayList<>();
        for (Role r : List.of(Role.OWNER, Role.ADMIN, Role.HR)) handlers.addAll(users.findAllByCompanyIdAndRole(company, r));
        handlers = handlers.stream().filter(u -> u.getEmpId() != null).limit(PEOPLE_SHOWN).toList();
        Map<Integer, String> names = people.names(company, handlers.stream().map(User::getEmpId).toList());
        StringBuilder who = new StringBuilder();
        for (User u : handlers) who.append("- ").append(u.getEmpId()).append(" | ").append(PromptInput.oneLine(names.getOrDefault(u.getEmpId(), "Employee " + u.getEmpId()), 60))
                .append(" | ").append(u.getRole()).append('\n');

        List<Project> open = projects.findByCompanyIdOrderByNameAsc(company).stream().filter(p -> p.getStatus() != ProjectStatus.ARCHIVED).limit(PROJECTS_SHOWN).toList();
        StringBuilder proj = new StringBuilder();
        for (Project p : open) proj.append("- ").append(p.getId()).append(" | ").append(PromptInput.oneLine(p.getProjectKey() + " " + p.getName(), 100)).append('\n');

        String ticket = "Category: " + t.getCategory() + "\nPriority: " + t.getPriority() + "\nStatus: " + t.getStatus()
                + "\nAssigned to: " + (t.getAssigneeEmpId() == null ? "nobody" : String.valueOf(t.getAssigneeEmpId()))
                + "\nSubject: " + PromptInput.oneLine(t.getSubject(), 160) + "\nDescription: " + t.getBody();
        String user = "Ticket:\n" + PromptInput.fence("TICKET", ticket)
                + "\n\nPeople who can handle tickets (employee number | name | role):\n" + PromptInput.fence("PEOPLE", who.length() == 0 ? "(none)" : who.toString())
                + "\n\nOpen projects (id | key and name):\n" + PromptInput.fence("PROJECTS", proj.length() == 0 ? "(none)" : proj.toString());
        String label = PromptCatalog.versionLabel(PromptCatalog.AGENT_TICKET, PromptCatalog.V1);

        AiResult<AiOutput> result = gateway.generate(new AiGateway.AiCall<>(AiFeature.AGENT, label,
                prompts.text(PromptCatalog.AGENT_TICKET, PromptCatalog.V1), user, AiOutput.class));

        Map<Integer, String> allowedPeople = new HashMap<>();
        for (User u : handlers) allowedPeople.put(u.getEmpId(), names.getOrDefault(u.getEmpId(), "Employee " + u.getEmpId()));
        Map<Long, String> allowedProjects = new HashMap<>();
        for (Project p : open) allowedProjects.put(p.getId(), p.getProjectKey() + " " + p.getName());

        List<Action> actions = clean(result.data(), t, allowedPeople, allowedProjects);
        if (actions.isEmpty()) throw new IllegalArgumentException("The agent had no useful suggestion for this ticket. Handle it by hand.");

        AgentProposal p = new AgentProposal();
        p.setCompanyId(company); p.setSubjectType(TICKET); p.setSubjectId(ticketId); p.setStatus(PENDING);
        p.setSummary(limit(blankTo(result.data().summary(), "Suggested next steps for this ticket."), 600));
        p.setActionsJson(write(actions)); p.setModel(result.model()); p.setPromptVersion(result.promptVersion()); p.setRequestedByEmpId(requester);
        p = proposals.save(p);
        audit.recordCurrent(AuditAction.AGENT_ACTION, "TICKET", String.valueOf(ticketId), "Agent proposed " + actions.size() + " step(s) for ticket #" + ticketId);
        return view(p, t.getSubject());
    }

    /** Keep only steps that are valid and actually change something; one per type, at most four. */
    List<Action> clean(AiOutput out, Ticket t, Map<Integer, String> allowedPeople, Map<Long, String> allowedProjects) {
        List<Action> list = new ArrayList<>();
        if (out == null || out.actions() == null) return list;
        Set<String> seen = new HashSet<>();
        for (AiAction a : out.actions()) {
            if (a == null || a.type() == null || list.size() >= MAX_ACTIONS) continue;
            String type = a.type().strip().toUpperCase(Locale.ROOT);
            if (!TYPES.contains(type) || seen.contains(type)) continue;
            String reason = limit(blankTo(a.reason(), null), 300);
            int before = list.size();
            switch (type) {
                case "ASSIGN" -> {
                    if (a.assigneeEmpId() != null && allowedPeople.containsKey(a.assigneeEmpId()) && !a.assigneeEmpId().equals(t.getAssigneeEmpId()))
                        list.add(new Action(type, a.assigneeEmpId(), allowedPeople.get(a.assigneeEmpId()), null, null, null, null, null, null, null, reason, null, null));
                }
                case "SET_PRIORITY" -> {
                    String v = up(a.priority());
                    if (HelpdeskService.PRIORITIES.contains(v) && !v.equals(t.getPriority()))
                        list.add(new Action(type, null, null, v, null, null, null, null, null, null, reason, null, null));
                }
                case "SET_CATEGORY" -> {
                    String v = up(a.category());
                    if (HelpdeskService.CATEGORIES.contains(v) && !v.equals(t.getCategory()))
                        list.add(new Action(type, null, null, null, v, null, null, null, null, null, reason, null, null));
                }
                case "REPLY" -> {
                    String r = blankTo(a.reply(), null);
                    if (r != null && r.length() >= 2) list.add(new Action(type, null, null, null, null, limit(r, 1500), null, null, null, null, reason, null, null));
                }
                case "CREATE_TASK" -> {
                    String title = blankTo(a.title(), null);
                    if (title != null && a.projectId() != null && allowedProjects.containsKey(a.projectId()))
                        list.add(new Action(type, null, null, null, null, null, a.projectId(), allowedProjects.get(a.projectId()),
                                limit(title.replaceAll("\\s+", " "), 120), limit(blankTo(a.description(), null), 1500), reason, null, null));
                }
                default -> { }
            }
            if (list.size() > before) seen.add(type);   // an invalid step does not use up its slot
        }
        return list;
    }

    // ---- recruitment ------------------------------------------------------------------------

    /** Not transactional on purpose (model call). The prompt gets no name, email or phone: the review does not need them. */
    public Map<String, Object> proposeForCandidate(Long candidateId) {
        Long company = cid();
        int requester = me();
        Candidate c = candidates.findByIdAndCompanyId(candidateId, company).orElseThrow(() -> new IllegalArgumentException("That candidate was not found."));
        if ("HIRED".equals(c.getStage())) throw new IllegalArgumentException("This candidate was already hired.");
        if (proposals.existsByCompanyIdAndSubjectTypeAndSubjectIdAndStatus(company, CANDIDATE, candidateId, PENDING))
            throw new IllegalArgumentException("The agent already has a suggestion waiting for this candidate. Approve or reject it first.");
        JobOpening o = openings.findByIdAndCompanyId(c.getOpeningId(), company).orElseThrow(() -> new IllegalArgumentException("That opening no longer exists."));
        List<CandidateNote> notes = candidateNotes.findByCompanyIdAndCandidateIdOrderByIdAsc(company, candidateId);
        StringBuilder hist = new StringBuilder();
        for (CandidateNote n : notes.stream().skip(Math.max(0, notes.size() - 15)).toList())
            hist.append("- ").append(n.getKind()).append(n.getScore() == null ? "" : " score " + n.getScore()).append(": ").append(PromptInput.oneLine(n.getBody(), 400)).append('\n');
        String panel;
        try { panel = String.valueOf(interviews.candidateReport(company, candidateId).get("overall")); } catch (RuntimeException e) { panel = "(no interviews)"; }

        String cand = "Current stage: " + c.getStage() + "\nOrigin: " + c.getOrigin();
        String opening = "Title: " + PromptInput.oneLine(o.getTitle(), 120) + "\nType: " + o.getEmploymentType() + "\nDescription: " + PromptInput.oneLine(o.getDescription(), 1500);
        String user = "Candidate:\n" + PromptInput.fence("CANDIDATE", cand)
                + "\n\nOpening:\n" + PromptInput.fence("OPENING", opening)
                + "\n\nNotes and interview feedback:\n" + PromptInput.fence("HISTORY", hist.length() == 0 ? "(none yet)" : hist.toString())
                + "\n\nInterview panel summary:\n" + PromptInput.fence("INTERVIEWS", PromptInput.oneLine(panel, 1200));
        String label = PromptCatalog.versionLabel(PromptCatalog.AGENT_CANDIDATE, PromptCatalog.V1);
        AiResult<AiOutput> result = gateway.generate(new AiGateway.AiCall<>(AiFeature.AGENT, label,
                prompts.text(PromptCatalog.AGENT_CANDIDATE, PromptCatalog.V1), user, AiOutput.class));

        List<Action> actions = cleanCandidate(result.data(), c);
        if (actions.isEmpty()) throw new IllegalArgumentException("The agent had no useful suggestion for this candidate. Decide by hand.");
        AgentProposal p = new AgentProposal();
        p.setCompanyId(company); p.setSubjectType(CANDIDATE); p.setSubjectId(candidateId); p.setStatus(PENDING);
        p.setSummary(limit(blankTo(result.data().summary(), "Suggested next steps for this candidate."), 600));
        p.setActionsJson(write(actions)); p.setModel(result.model()); p.setPromptVersion(result.promptVersion()); p.setRequestedByEmpId(requester);
        p = proposals.save(p);
        audit.recordCurrent(AuditAction.AGENT_ACTION, "CANDIDATE", String.valueOf(candidateId), "Agent proposed " + actions.size() + " step(s) for a candidate");
        return view(p, subject(p));
    }

    /** Moves are limited to what a person could do by hand; the agent can never mark someone as hired. */
    List<Action> cleanCandidate(AiOutput out, Candidate c) {
        List<Action> list = new ArrayList<>();
        if (out == null || out.actions() == null) return list;
        Set<String> seen = new HashSet<>();
        for (AiAction a : out.actions()) {
            if (a == null || a.type() == null || list.size() >= 2) continue;
            String type = a.type().strip().toUpperCase(Locale.ROOT);
            if (seen.contains(type)) continue;
            String reason = limit(blankTo(a.reason(), null), 300);
            int before = list.size();
            if ("MOVE_STAGE".equals(type)) {
                String to = up(a.stage()), from = c.getStage();
                boolean legal = RecruitmentService.STAGES.contains(to) && !"HIRED".equals(to) && !to.equals(from)
                        && !("REJECTED".equals(from) && !"APPLIED".equals(to));
                String why = blankTo(a.note(), null);
                if (legal && ("REJECTED".equals(to) ? why != null && why.length() >= 3 : true))
                    list.add(new Action(type, null, null, null, null, null, null, null, null, null, reason, to, "REJECTED".equals(to) ? limit(why, 200) : null));
            } else if ("ADD_NOTE".equals(type)) {
                String n = blankTo(a.note(), null);
                if (n != null && n.length() >= 2) list.add(new Action(type, null, null, null, null, null, null, null, null, null, reason, null, limit(n, 1500)));
            }
            if (list.size() > before) seen.add(type);
        }
        return list;
    }

    @Transactional
    Map<String, Object> approveCandidate(AgentProposal p, List<Integer> accept, int me, Long company) {
        Candidate c = candidates.findByIdAndCompanyId(p.getSubjectId(), company).orElseThrow(() -> new IllegalArgumentException("That candidate no longer exists."));
        List<Action> actions = read(p.getActionsJson());
        List<Integer> chosen = accept == null ? null : accept.stream().distinct().sorted().toList();
        if (chosen != null) for (int i : chosen) if (i < 0 || i >= actions.size()) throw new IllegalArgumentException("Choose from the steps listed.");
        if (chosen != null && chosen.isEmpty()) throw new IllegalArgumentException("Choose at least one step, or reject the suggestion.");
        List<String> done = new ArrayList<>();
        for (int i = 0; i < actions.size(); i++) {
            if (chosen != null && !chosen.contains(i)) continue;
            Action a = actions.get(i);
            if ("ADD_NOTE".equals(a.type())) { recruitment.addNote(company, c.getId(), me, "NOTE", null, "[AI agent, approved] " + a.note()); done.add("added a note"); }
            else if ("MOVE_STAGE".equals(a.type())) { recruitment.moveStage(company, c.getId(), a.stage(), a.note()); done.add("moved to " + a.stage()); }
        }
        p.setStatus(APPROVED); p.setDecidedByEmpId(me); p.setDecidedAt(LocalDateTime.now());
        p.setOutcome(limit("Done: " + String.join(", ", done) + ".", 600));
        proposals.save(p);
        audit.recordCurrent(AuditAction.AGENT_ACTION, "CANDIDATE", String.valueOf(c.getId()), "Approved agent suggestion #" + p.getId() + ": " + String.join(", ", done));
        return view(p, subject(p));
    }

    // ---- decide ----------------------------------------------------------------------------

    /** All-or-nothing: if any chosen step fails, nothing is applied and the proposal stays pending. */
    @Transactional
    public Map<String, Object> approve(Long id, List<Integer> accept, String replyOverride) {
        Long company = cid();
        int me = me();
        AgentProposal p = require(id);
        if (!PENDING.equals(p.getStatus())) throw new IllegalArgumentException("This suggestion was already " + p.getStatus().toLowerCase() + ".");
        if (CANDIDATE.equals(p.getSubjectType())) return approveCandidate(p, accept, me, company);
        Ticket t = tickets.findByIdAndCompanyId(p.getSubjectId(), company).orElseThrow(() -> new IllegalArgumentException("That ticket no longer exists."));
        if ("CLOSED".equals(t.getStatus())) throw new IllegalArgumentException("The ticket was closed meanwhile, so these steps no longer apply. Reject this suggestion.");
        List<Action> actions = read(p.getActionsJson());
        List<Integer> chosen = accept == null ? null : accept.stream().distinct().sorted().toList();
        if (chosen != null) for (int i : chosen) if (i < 0 || i >= actions.size()) throw new IllegalArgumentException("Choose from the steps listed.");
        if (chosen != null && chosen.isEmpty()) throw new IllegalArgumentException("Choose at least one step, or reject the suggestion.");

        List<String> done = new ArrayList<>();
        // Update first (assign, priority, category) so the reply goes out on an already-routed ticket.
        String priority = null, category = null; Integer assignee = null;
        for (int i = 0; i < actions.size(); i++) {
            if (chosen != null && !chosen.contains(i)) continue;
            Action a = actions.get(i);
            switch (a.type()) {
                case "ASSIGN" -> { assignee = a.assigneeEmpId(); done.add("assigned to " + a.assigneeName()); }
                case "SET_PRIORITY" -> { priority = a.priority(); done.add("priority " + a.priority()); }
                case "SET_CATEGORY" -> { category = a.category(); done.add("category " + a.category()); }
                default -> { }
            }
        }
        if (assignee != null || priority != null || category != null) desk.update(company, t.getId(), new HelpdeskService.UpdateInput(null, priority, category, assignee, null));
        for (int i = 0; i < actions.size(); i++) {
            if (chosen != null && !chosen.contains(i)) continue;
            Action a = actions.get(i);
            if ("REPLY".equals(a.type())) {
                String body = replyOverride != null && !replyOverride.isBlank() ? replyOverride.strip() : a.reply();
                desk.comment(company, t.getId(), me, true, body, false);
                done.add("replied to the requester");
            } else if ("CREATE_TASK".equals(a.type())) {
                String desc = (a.description() == null ? "" : a.description() + "\n\n") + "Raised from helpdesk ticket #" + t.getId() + ": " + t.getSubject();
                IssueResponse issue = issueService.create(a.projectId(), new IssueRequest(a.title(), limit(desc, 10000), IssueType.TASK,
                        IssuePriority.MEDIUM, null, null, null, List.of("ai-draft", "from-ticket")));
                done.add("created task " + issue.key());
            }
        }
        p.setStatus(APPROVED); p.setDecidedByEmpId(me); p.setDecidedAt(LocalDateTime.now());
        p.setOutcome(limit("Done: " + String.join(", ", done) + ".", 600));
        proposals.save(p);
        audit.recordCurrent(AuditAction.AGENT_ACTION, "TICKET", String.valueOf(t.getId()), "Approved agent suggestion #" + id + ": " + String.join(", ", done));
        return view(p, t.getSubject());
    }

    @Transactional
    public Map<String, Object> reject(Long id, String reason) {
        AgentProposal p = require(id);
        if (!PENDING.equals(p.getStatus())) throw new IllegalArgumentException("This suggestion was already " + p.getStatus().toLowerCase() + ".");
        p.setStatus(REJECTED); p.setDecidedByEmpId(me()); p.setDecidedAt(LocalDateTime.now());
        p.setOutcome(limit(blankTo(reason, "Rejected."), 600));
        proposals.save(p);
        audit.recordCurrent(AuditAction.AGENT_ACTION, p.getSubjectType(), String.valueOf(p.getSubjectId()), "Rejected agent suggestion #" + id);
        return view(p, subject(p));
    }

    // ---- read ------------------------------------------------------------------------------

    public List<Map<String, Object>> list(String status, Long ticketId, Long candidateId) {
        Long company = cid();
        List<AgentProposal> rows;
        if (candidateId != null) rows = proposals.findByCompanyIdAndSubjectTypeAndSubjectIdOrderByIdDesc(company, CANDIDATE, candidateId);
        else if (ticketId != null) rows = proposals.findByCompanyIdAndSubjectTypeAndSubjectIdOrderByIdDesc(company, TICKET, ticketId);
        else if (status != null && !status.isBlank()) rows = proposals.findTop100ByCompanyIdAndStatusOrderByIdDesc(company, status.toUpperCase(Locale.ROOT));
        else rows = proposals.findTop100ByCompanyIdOrderByIdDesc(company);
        return rows.stream().map(p -> view(p, subject(p))).toList();
    }

    public Map<String, Object> get(Long id) { AgentProposal p = require(id); return view(p, subject(p)); }

    public long pendingCount() { return proposals.findTop100ByCompanyIdAndStatusOrderByIdDesc(cid(), PENDING).size(); }

    // ---- helpers ---------------------------------------------------------------------------

    private AgentProposal require(Long id) {
        return proposals.findByIdAndCompanyId(id, cid()).orElseThrow(() -> new IllegalArgumentException("That suggestion no longer exists."));
    }

    private String subject(AgentProposal p) {
        return subjectTitle(p.getSubjectType(), p.getSubjectId());
    }

    private String subjectTitle(String type, Long id) {
        if (CANDIDATE.equals(type)) {
            return candidates.findByIdAndCompanyId(id, cid()).map(c -> "Candidate: " + c.getFullName()).orElse("(deleted candidate)");
        }
        return tickets.findByIdAndCompanyId(id, cid()).map(Ticket::getSubject).orElse("(deleted ticket)");
    }

    private Map<String, Object> view(AgentProposal p, String subject) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId()); m.put("subjectType", p.getSubjectType()); m.put("subjectId", p.getSubjectId()); m.put("subject", subject);
        m.put("status", p.getStatus()); m.put("summary", p.getSummary()); m.put("actions", read(p.getActionsJson()));
        m.put("model", p.getModel()); m.put("promptVersion", p.getPromptVersion());
        m.put("requestedByEmpId", p.getRequestedByEmpId()); m.put("decidedByEmpId", p.getDecidedByEmpId());
        m.put("decidedAt", p.getDecidedAt()); m.put("outcome", p.getOutcome()); m.put("createdAt", p.getCreatedAt());
        return m;
    }

    private String write(List<Action> actions) {
        try { return json.writeValueAsString(actions); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private List<Action> read(String s) {
        try { return json.readValue(s, new TypeReference<List<Action>>() {}); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String up(String s) { return s == null ? "" : s.strip().toUpperCase(Locale.ROOT); }
    private static String blankTo(String s, String fallback) { return s == null || s.isBlank() ? fallback : s.strip(); }
    private static String limit(String s, int max) { return s == null ? null : (s.length() <= max ? s : s.substring(0, max)); }
}
