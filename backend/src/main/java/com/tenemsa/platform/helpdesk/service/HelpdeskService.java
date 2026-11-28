package com.tenemsa.platform.helpdesk.service;

import com.tenemsa.platform.helpdesk.model.Ticket;
import com.tenemsa.platform.helpdesk.model.TicketComment;
import com.tenemsa.platform.helpdesk.repository.TicketCommentRepository;
import com.tenemsa.platform.helpdesk.repository.TicketRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.performance.service.PeopleLookup;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Employee requests to IT, HR, finance or facilities. The person who raised a ticket and the agents (admins and HR) can see it; internal
 * notes are for agents only. A reply on a resolved ticket reopens it.
 */
@Service
public class HelpdeskService {

    public static final Set<String> CATEGORIES = Set.of("IT", "HR", "FINANCE", "FACILITIES", "OTHER");
    public static final Set<String> PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH");
    public static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED");
    public static final int PER_DAY = 10;
    public static final int STALE_DAYS = 3;

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final PeopleLookup people;
    private final NotificationService notifications;

    public HelpdeskService(TicketRepository tickets, TicketCommentRepository comments, PeopleLookup people, NotificationService notifications) {
        this.tickets = tickets; this.comments = comments; this.people = people; this.notifications = notifications;
    }

    private static String text(String s, int min, int max, String what) {
        String t = s == null ? "" : s.trim();
        if (t.length() < min || t.length() > max) throw new IllegalArgumentException(what + " needs " + min + " to " + max + " characters.");
        return t;
    }

    private void notify(Long companyId, Integer emp, String message) {
        if (emp == null) return;
        try { notifications.sendInAppOnly(companyId, List.of(emp), "TICKET", message); } catch (RuntimeException ignored) { /* the ticket matters more than the notice */ }
    }

    private Ticket load(Long companyId, Long id, int me, boolean agent) {
        Ticket t = tickets.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That ticket no longer exists."));
        if (!agent && t.getRequesterEmpId() != me) throw new AccessDeniedException("You can only see your own tickets.");
        return t;
    }

    @Transactional
    public Ticket create(Long companyId, int me, String category, String subject, String body, String priority) {
        String c = category == null ? "" : category.toUpperCase();
        if (!CATEGORIES.contains(c)) throw new IllegalArgumentException("Choose a category.");
        String p = priority == null || priority.isBlank() ? "MEDIUM" : priority.toUpperCase();
        if (!PRIORITIES.contains(p)) throw new IllegalArgumentException("Choose a priority.");
        if (tickets.countByCompanyIdAndRequesterEmpIdAndCreatedAtAfter(companyId, me, LocalDateTime.now().minusDays(1)) >= PER_DAY) throw new IllegalArgumentException("You have raised many tickets today. Please add to an existing one or try tomorrow.");
        Ticket t = new Ticket();
        t.setCompanyId(companyId); t.setRequesterEmpId(me); t.setCategory(c); t.setPriority(p); t.setStatus("OPEN");
        t.setSubject(text(subject, 5, 160, "The subject")); t.setBody(text(body, 10, 2000, "The description"));
        return tickets.save(t);
    }

    @Transactional
    public TicketComment comment(Long companyId, Long id, int me, boolean agent, String body, boolean internal) {
        Ticket t = load(companyId, id, me, agent);
        if ("CLOSED".equals(t.getStatus())) throw new IllegalArgumentException("This ticket is closed. Raise a new one if you need more help.");
        if (internal && !agent) throw new AccessDeniedException("Only agents can write internal notes.");
        TicketComment c = new TicketComment();
        c.setTicketId(id); c.setCompanyId(companyId); c.setAuthorEmpId(me); c.setBody(text(body, 2, 2000, "The reply")); c.setInternalNote(internal);
        c = comments.save(c);
        boolean fromRequester = t.getRequesterEmpId() == me;
        if (fromRequester && "RESOLVED".equals(t.getStatus())) { t.setStatus("OPEN"); t.setResolvedAt(null); }
        if (fromRequester && "WAITING".equals(t.getStatus())) t.setStatus("IN_PROGRESS");
        t.setUpdatedAt(LocalDateTime.now());
        tickets.save(t);
        if (!internal) { if (fromRequester) notify(companyId, t.getAssigneeEmpId(), "New reply on ticket #" + id + ": " + t.getSubject()); else notify(companyId, t.getRequesterEmpId(), "There is a reply on your ticket #" + id + "."); }
        return c;
    }

    public record UpdateInput(String status, String priority, String category, Integer assigneeEmpId, Boolean unassign) {}

    @Transactional
    public Ticket update(Long companyId, Long id, UpdateInput in) {
        Ticket t = tickets.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That ticket no longer exists."));
        String before = t.getStatus();
        if (in.priority() != null) { String p = in.priority().toUpperCase(); if (!PRIORITIES.contains(p)) throw new IllegalArgumentException("Choose a priority."); t.setPriority(p); }
        if (in.category() != null) { String c = in.category().toUpperCase(); if (!CATEGORIES.contains(c)) throw new IllegalArgumentException("Choose a category."); t.setCategory(c); }
        if (Boolean.TRUE.equals(in.unassign())) t.setAssigneeEmpId(null);
        else if (in.assigneeEmpId() != null) {
            if (!people.exists(companyId, in.assigneeEmpId())) throw new IllegalArgumentException("Choose someone from your company.");
            boolean changed = !in.assigneeEmpId().equals(t.getAssigneeEmpId());
            t.setAssigneeEmpId(in.assigneeEmpId());
            if (changed) notify(companyId, in.assigneeEmpId(), "Ticket #" + id + " was assigned to you: " + t.getSubject());
            if ("OPEN".equals(t.getStatus()) && in.status() == null) t.setStatus("IN_PROGRESS");
        }
        if (in.status() != null) {
            String s = in.status().toUpperCase();
            if (!STATUSES.contains(s)) throw new IllegalArgumentException("Choose a status.");
            t.setStatus(s);
            t.setResolvedAt("RESOLVED".equals(s) || "CLOSED".equals(s) ? (t.getResolvedAt() == null ? LocalDateTime.now() : t.getResolvedAt()) : null);
        }
        t.setUpdatedAt(LocalDateTime.now());
        tickets.save(t);
        if (!before.equals(t.getStatus())) notify(companyId, t.getRequesterEmpId(), "Your ticket #" + id + " is now " + t.getStatus().toLowerCase().replace('_', ' ') + ".");
        return t;
    }

    /** The person who raised it can close it, or reopen it after it was resolved. */
    @Transactional
    public Ticket requesterAction(Long companyId, Long id, int me, String action) {
        Ticket t = load(companyId, id, me, false);
        if ("close".equals(action)) { t.setStatus("CLOSED"); if (t.getResolvedAt() == null) t.setResolvedAt(LocalDateTime.now()); }
        else if ("reopen".equals(action)) {
            if (!"RESOLVED".equals(t.getStatus()) && !"CLOSED".equals(t.getStatus())) throw new IllegalArgumentException("Only a resolved or closed ticket can be reopened.");
            t.setStatus("OPEN"); t.setResolvedAt(null);
        } else throw new IllegalArgumentException("Choose close or reopen.");
        t.setUpdatedAt(LocalDateTime.now());
        return tickets.save(t);
    }

    // ---- views ----
    private List<Map<String, Object>> rows(Long companyId, List<Ticket> list) {
        Set<Integer> ids = new HashSet<>();
        list.forEach(t -> { ids.add(t.getRequesterEmpId()); if (t.getAssigneeEmpId() != null) ids.add(t.getAssigneeEmpId()); });
        Map<Integer, String> names = people.names(companyId, ids);
        LocalDateTime staleBefore = LocalDateTime.now().minusDays(STALE_DAYS);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Ticket t : list) {
            boolean open = !"RESOLVED".equals(t.getStatus()) && !"CLOSED".equals(t.getStatus());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId()); m.put("subject", t.getSubject()); m.put("category", t.getCategory()); m.put("priority", t.getPriority()); m.put("status", t.getStatus());
            m.put("requesterEmpId", t.getRequesterEmpId()); m.put("requester", names.getOrDefault(t.getRequesterEmpId(), "Former member"));
            m.put("assigneeEmpId", t.getAssigneeEmpId()); m.put("assignee", t.getAssigneeEmpId() == null ? null : names.getOrDefault(t.getAssigneeEmpId(), "Former member"));
            m.put("createdAt", t.getCreatedAt().toString()); m.put("updatedAt", t.getUpdatedAt().toString()); m.put("stale", open && t.getUpdatedAt().isBefore(staleBefore));
            out.add(m);
        }
        return out;
    }

    /** scope "all" is for agents; everyone else always gets only their own. */
    public List<Map<String, Object>> list(Long companyId, int me, boolean agent, boolean all, String status, String q) {
        List<Ticket> src = agent && all ? tickets.findByCompanyIdOrderByIdDesc(companyId) : tickets.findByCompanyIdAndRequesterEmpIdOrderByIdDesc(companyId, me);
        String needle = q == null ? "" : q.trim().toLowerCase();
        List<Ticket> filtered = src.stream().filter(t -> status == null || status.isBlank() || ("ACTIVE".equals(status) ? !"CLOSED".equals(t.getStatus()) && !"RESOLVED".equals(t.getStatus()) : status.equalsIgnoreCase(t.getStatus())))
                .filter(t -> needle.isEmpty() || t.getSubject().toLowerCase().contains(needle) || String.valueOf(t.getId()).equals(needle)).limit(200).collect(Collectors.toList());
        return rows(companyId, filtered);
    }

    public Map<String, Object> detail(Long companyId, Long id, int me, boolean agent) {
        Ticket t = load(companyId, id, me, agent);
        Map<String, Object> m = new LinkedHashMap<>(rows(companyId, List.of(t)).get(0));
        m.put("body", t.getBody()); m.put("resolvedAt", t.getResolvedAt() == null ? null : t.getResolvedAt().toString());
        List<TicketComment> cs = comments.findByCompanyIdAndTicketIdOrderByIdAsc(companyId, id).stream().filter(c -> agent || !c.isInternalNote()).toList();
        Map<Integer, String> names = people.names(companyId, cs.stream().map(TicketComment::getAuthorEmpId).collect(Collectors.toSet()));
        m.put("comments", cs.stream().map(c -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", c.getId()); x.put("author", names.getOrDefault(c.getAuthorEmpId(), "Former member")); x.put("body", c.getBody()); x.put("internal", c.isInternalNote()); x.put("at", c.getCreatedAt().toString());
            x.put("mine", c.getAuthorEmpId() == me); return x;
        }).toList());
        m.put("isRequester", t.getRequesterEmpId() == me);
        return m;
    }

    public Map<String, Object> summary(Long companyId) {
        List<Ticket> all = tickets.findByCompanyIdOrderByIdDesc(companyId);
        Map<String, Long> by = all.stream().collect(Collectors.groupingBy(Ticket::getStatus, Collectors.counting()));
        LocalDateTime staleBefore = LocalDateTime.now().minusDays(STALE_DAYS);
        Map<String, Object> m = new LinkedHashMap<>();
        for (String s : List.of("OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED")) m.put(s, by.getOrDefault(s, 0L));
        m.put("unassigned", all.stream().filter(t -> t.getAssigneeEmpId() == null && ("OPEN".equals(t.getStatus()) || "IN_PROGRESS".equals(t.getStatus()))).count());
        m.put("stale", all.stream().filter(t -> !"RESOLVED".equals(t.getStatus()) && !"CLOSED".equals(t.getStatus()) && t.getUpdatedAt().isBefore(staleBefore)).count());
        return m;
    }
}
