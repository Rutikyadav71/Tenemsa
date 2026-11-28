package com.tenemsa.platform.timetrack.controller;

import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.security.AuthContext;
import com.tenemsa.platform.timetrack.model.TimeEntry;
import com.tenemsa.platform.timetrack.service.TimeService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

/** Time logging and the views built on it. Everyone with project access can log their own time. */
@RestController
@RequestMapping("/api/time")
@PreAuthorize("hasAuthority('project:view')")
public class TimeController {

    private final TimeService time;
    private final AuthContext auth;
    private final UserRepository users;

    public TimeController(TimeService time, AuthContext auth, UserRepository users) { this.time = time; this.auth = auth; this.users = users; }

    private Long company() { return auth.currentCompanyId(); }
    private int me() {
        Integer id = users.findByEmailAndCompanyId(auth.currentEmail(), company()).map(u -> u.getEmpId()).orElse(null);
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }
    private boolean seesEveryone() { return auth.hasAuthority("user:view:any"); }

    private static LocalDate date(String s, String what) {
        try { return LocalDate.parse(s == null ? "" : s.trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid " + what + "."); }
    }

    public record EntryRequest(Long issueId, Long projectId, String date, Integer minutes, String note) {}

    @PostMapping("/entries")
    public ResponseEntity<?> log(@RequestBody EntryRequest r) {
        TimeEntry e = time.log(company(), me(), r.issueId(), r.projectId(), date(r.date(), "day"), r.minutes(), r.note());
        return ResponseEntity.status(201).body(Map.of("id", e.getId()));
    }

    @PutMapping("/entries/{id}")
    public Map<String, Object> update(@PathVariable Long id, @RequestBody EntryRequest r) {
        TimeEntry e = time.update(company(), me(), id, r.date() == null ? null : date(r.date(), "day"), r.minutes(), r.note());
        return Map.of("id", e.getId());
    }

    @DeleteMapping("/entries/{id}")
    public Map<String, Object> delete(@PathVariable Long id) { time.delete(company(), me(), id); return Map.of("ok", true); }

    /** A week from Monday. Others' timesheets need user:view:any. */
    @GetMapping("/week")
    public List<Map<String, Object>> week(@RequestParam(required = false) String start, @RequestParam(required = false) Integer empId) {
        LocalDate monday = (start == null || start.isBlank() ? LocalDate.now() : date(start, "week")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        int target = empId == null ? me() : empId;
        if (target != me() && !seesEveryone()) throw new AccessDeniedException("You can only see your own timesheet.");
        return time.week(company(), target, monday);
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@RequestParam String from, @RequestParam String to, @RequestParam(required = false) Long projectId) {
        return time.summary(company(), date(from, "start date"), date(to, "end date"), seesEveryone() ? null : me(), projectId);
    }

    @PreAuthorize("hasAuthority('user:view:any')")
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(@RequestParam String from, @RequestParam String to) {
        String csv = time.exportCsv(company(), date(from, "start date"), date(to, "end date"), null);
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"timesheets-" + from + "-to-" + to + ".csv\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/workload")
    public Map<String, Object> workload(@RequestParam(required = false) Long projectId) { return time.workload(company(), projectId); }

    @GetMapping("/roadmap")
    public List<Map<String, Object>> roadmap() { return time.roadmap(company()); }
}
