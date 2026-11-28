package com.tenemsa.platform.org.service;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.auth.repository.RefreshTokenRepository;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.org.model.EmployeeExit;
import com.tenemsa.platform.org.repository.EmployeeExitRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Employee exit: record the last working day, start the offboarding checklist, and switch the account off after that day.
 * Payroll reads these rows so a leaver is still paid for the days worked in their final month (see PayrollService.createRun).
 * Owners cannot be offboarded here (the company would be left without one).
 */
@Service
public class ExitService {

    private final EmployeeExitRepository exits;
    private final UserRepository users;
    private final OrgService org;
    private final RefreshTokenRepository tokens;
    private final AuditService audit;

    public ExitService(EmployeeExitRepository exits, UserRepository users, OrgService org, RefreshTokenRepository tokens, AuditService audit) {
        this.exits = exits; this.users = users; this.org = org; this.tokens = tokens; this.audit = audit;
    }

    @Transactional
    public EmployeeExit schedule(Long companyId, Long userId, LocalDate lastDay, String reason, User by) {
        User person = users.findByIdAndCompanyId(userId, companyId).orElseThrow(() -> new IllegalArgumentException("That person is not in your company."));
        if (person.getRole() == Role.OWNER || person.isPrimaryOwner()) throw new IllegalArgumentException("The company owner can't be offboarded here.");
        if (person.getId().equals(by.getId())) throw new IllegalArgumentException("You can't start your own exit. Ask another admin.");
        if (person.isFrozen()) throw new IllegalArgumentException(person.getName() + "'s account is already switched off.");
        if (lastDay == null) throw new IllegalArgumentException("Choose the last working day.");
        if (lastDay.isBefore(LocalDate.now().minusDays(30)) || lastDay.isAfter(LocalDate.now().plusDays(365))) throw new IllegalArgumentException("The last working day must be within the last 30 days or the next year.");
        if (exits.findByCompanyIdAndUserId(companyId, userId).isPresent()) throw new IllegalArgumentException(person.getName() + " already has an exit planned.");
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        if (why != null && why.length() > 300) throw new IllegalArgumentException("Keep the reason under 300 characters.");

        EmployeeExit e = new EmployeeExit();
        e.setCompanyId(companyId); e.setUserId(userId); e.setLastWorkingDay(lastDay); e.setReason(why); e.setCreatedBy(by.getEmail());
        e = exits.save(e);
        // Check first instead of catching: an exception thrown inside OrgService.start would mark this whole transaction rollback-only.
        boolean hasOpen = org.listFor(companyId, userId).stream().anyMatch(c -> "OFFBOARDING".equals(c.get("kind")) && !Boolean.TRUE.equals(c.get("complete")));
        if (!hasOpen) org.start(companyId, userId, "OFFBOARDING", LocalDate.now(), by.getEmail());
        audit.record(companyId, by.getId(), by.getName(), AuditAction.EMPLOYEE_EXIT, "USER", String.valueOf(userId),
                "Planned the exit of " + person.getName() + " with last working day " + lastDay);
        if (!lastDay.isAfter(LocalDate.now().minusDays(1))) return e; // today or later: the sweep handles it when the day has passed
        return sweepOne(e) ? exits.findById(e.getId()).orElse(e) : e;
    }

    @Transactional
    public void cancel(Long companyId, Long userId, User by) {
        EmployeeExit e = exits.findByCompanyIdAndUserId(companyId, userId).orElseThrow(() -> new IllegalArgumentException("No exit is planned for that person."));
        if (EmployeeExit.COMPLETED.equals(e.getStatus())) throw new IllegalArgumentException("This exit is already complete. Ask a platform administrator to restore the account.");
        exits.delete(e);
        audit.record(companyId, by.getId(), by.getName(), AuditAction.EMPLOYEE_EXIT, "USER", String.valueOf(userId), "Cancelled a planned exit");
    }

    public List<Map<String, Object>> list(Long companyId) {
        Map<Long, User> who = new HashMap<>();
        users.findAllByCompanyId(companyId).forEach(u -> who.put(u.getId(), u));
        List<Map<String, Object>> out = new ArrayList<>();
        for (EmployeeExit e : exits.findByCompanyId(companyId)) {
            User u = who.get(e.getUserId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", e.getUserId()); m.put("name", u == null ? "Former member" : u.getName()); m.put("lastWorkingDay", e.getLastWorkingDay().toString());
            m.put("reason", e.getReason()); m.put("status", e.getStatus());
            out.add(m);
        }
        out.sort(Comparator.comparing(m -> (String) m.get("lastWorkingDay")));
        return out;
    }

    /** Switches off every account whose last working day has passed. Runs every night. */
    @Scheduled(cron = "${exits.sweep.cron:0 10 0 * * *}")
    public void sweep() {
        for (EmployeeExit e : exits.findByStatusAndLastWorkingDayBefore(EmployeeExit.ACTIVE, LocalDate.now())) {
            try { sweepOne(e); } catch (RuntimeException ignored) { /* one bad row must not stop the others; it is retried tomorrow */ }
        }
    }

    /** Returns true when the account was switched off. */
    @Transactional
    public boolean sweepOne(EmployeeExit e) {
        if (!EmployeeExit.ACTIVE.equals(e.getStatus()) || !e.getLastWorkingDay().isBefore(LocalDate.now())) return false;
        User u = users.findByIdAndCompanyId(e.getUserId(), e.getCompanyId()).orElse(null);
        if (u != null) {
            u.setFrozen(true);
            users.save(u);
            tokens.revokeAllForUser(u.getId());
        }
        e.setStatus(EmployeeExit.COMPLETED); e.setCompletedAt(LocalDateTime.now());
        exits.save(e);
        audit.record(e.getCompanyId(), null, "System", AuditAction.EMPLOYEE_EXIT, "USER", String.valueOf(e.getUserId()),
                "Switched off the account after the last working day " + e.getLastWorkingDay());
        return true;
    }
}
