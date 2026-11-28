package com.tenemsa.platform.timetrack.service;

import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.project.issue.model.Issue;
import com.tenemsa.platform.project.issue.model.IssueStatus;
import com.tenemsa.platform.project.issue.repository.IssueRepository;
import com.tenemsa.platform.project.model.Project;
import com.tenemsa.platform.project.model.ProjectStatus;
import com.tenemsa.platform.project.repository.ProjectRepository;
import com.tenemsa.platform.project.sprint.model.Sprint;
import com.tenemsa.platform.project.sprint.repository.SprintRepository;
import com.tenemsa.platform.timetrack.model.TimeEntry;
import com.tenemsa.platform.timetrack.repository.TimeEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Time logging, the weekly timesheet, team workload and the sprint roadmap. */
@Service
public class TimeService {

    /** People can add or change time for today and the previous 60 days. */
    public static final int EDIT_WINDOW_DAYS = 60;
    public static final int MAX_MINUTES_PER_DAY = 24 * 60;

    private final TimeEntryRepository entries;
    private final IssueRepository issues;
    private final ProjectRepository projects;
    private final SprintRepository sprints;
    private final UserRepository users;

    public TimeService(TimeEntryRepository entries, IssueRepository issues, ProjectRepository projects, SprintRepository sprints, UserRepository users) {
        this.entries = entries; this.issues = issues; this.projects = projects; this.sprints = sprints; this.users = users;
    }

    // ---- logging -----------------------------------------------------------------------------------------------

    private void checkDate(LocalDate d) {
        if (d == null) throw new IllegalArgumentException("Choose the day you worked.");
        LocalDate today = LocalDate.now();
        if (d.isAfter(today)) throw new IllegalArgumentException("You can't log time for a future day.");
        if (d.isBefore(today.minusDays(EDIT_WINDOW_DAYS))) throw new IllegalArgumentException("Time can only be logged or changed for the last " + EDIT_WINDOW_DAYS + " days.");
    }

    private static int checkMinutes(Integer m) {
        if (m == null || m < 1 || m > MAX_MINUTES_PER_DAY) throw new IllegalArgumentException("Enter between 1 minute and 24 hours.");
        return m;
    }

    private static String checkNote(String n) {
        String t = n == null ? "" : n.trim();
        if (t.length() > 200) throw new IllegalArgumentException("Keep the note under 200 characters.");
        return t.isEmpty() ? null : t;
    }

    private void checkDayTotal(Long companyId, int empId, LocalDate d, int adding, Long ignoreId) {
        int sum = entries.findByCompanyIdAndEmpIdAndWorkDate(companyId, empId, d).stream().filter(e -> !e.getId().equals(ignoreId)).mapToInt(TimeEntry::getMinutes).sum();
        if (sum + adding > MAX_MINUTES_PER_DAY) throw new IllegalArgumentException("That would be more than 24 hours on one day.");
    }

    /** Fills issue and project: a task gives its project; otherwise the project must be named. */
    private void target(TimeEntry e, Long companyId, Long issueId, Long projectId) {
        if (issueId != null) {
            Issue i = issues.findByIdAndCompanyId(issueId, companyId).orElseThrow(() -> new IllegalArgumentException("That task no longer exists."));
            e.setIssueId(i.getId()); e.setProjectId(i.getProjectId());
        } else if (projectId != null) {
            Project p = projects.findByIdAndCompanyId(projectId, companyId).orElseThrow(() -> new IllegalArgumentException("That project no longer exists."));
            e.setIssueId(null); e.setProjectId(p.getId());
        } else throw new IllegalArgumentException("Choose a task or a project.");
    }

    @Transactional
    public TimeEntry log(Long companyId, int empId, Long issueId, Long projectId, LocalDate date, Integer minutes, String note) {
        checkDate(date);
        int m = checkMinutes(minutes);
        checkDayTotal(companyId, empId, date, m, null);
        TimeEntry e = new TimeEntry();
        e.setCompanyId(companyId); e.setEmpId(empId); e.setWorkDate(date); e.setMinutes(m); e.setNote(checkNote(note));
        target(e, companyId, issueId, projectId);
        return entries.save(e);
    }

    private TimeEntry mine(Long companyId, int empId, Long id) {
        TimeEntry e = entries.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That entry no longer exists."));
        if (e.getEmpId() != empId) throw new org.springframework.security.access.AccessDeniedException("You can only change your own time.");
        return e;
    }

    @Transactional
    public TimeEntry update(Long companyId, int empId, Long id, LocalDate date, Integer minutes, String note) {
        TimeEntry e = mine(companyId, empId, id);
        checkDate(e.getWorkDate());
        LocalDate d = date == null ? e.getWorkDate() : date;
        checkDate(d);
        int m = minutes == null ? e.getMinutes() : checkMinutes(minutes);
        checkDayTotal(companyId, empId, d, m, id);
        e.setWorkDate(d); e.setMinutes(m);
        if (note != null) e.setNote(checkNote(note));
        return entries.save(e);
    }

    @Transactional
    public void delete(Long companyId, int empId, Long id) {
        TimeEntry e = mine(companyId, empId, id);
        checkDate(e.getWorkDate());
        entries.delete(e);
    }

    // ---- views -------------------------------------------------------------------------------------------------

    private Map<Long, Issue> issuesOf(Long companyId, Collection<TimeEntry> list) {
        Set<Long> ids = list.stream().map(TimeEntry::getIssueId).filter(Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of() : issues.findByCompanyIdAndIdIn(companyId, ids).stream().collect(Collectors.toMap(Issue::getId, i -> i));
    }

    private Map<Long, Project> projectsOf(Long companyId) {
        return projects.findByCompanyIdOrderByNameAsc(companyId).stream().collect(Collectors.toMap(Project::getId, p -> p));
    }

    private List<Map<String, Object>> rows(Long companyId, List<TimeEntry> list, boolean withPerson) {
        Map<Long, Issue> is = issuesOf(companyId, list);
        Map<Long, Project> ps = projectsOf(companyId);
        Map<Integer, String> names = withPerson ? nameMap(companyId, list.stream().map(TimeEntry::getEmpId).collect(Collectors.toSet())) : Map.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (TimeEntry e : list) {
            Issue i = e.getIssueId() == null ? null : is.get(e.getIssueId());
            Project p = ps.get(e.getProjectId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId()); m.put("date", e.getWorkDate().toString()); m.put("minutes", e.getMinutes()); m.put("note", e.getNote());
            m.put("issueId", e.getIssueId()); m.put("issueKey", i == null || p == null ? null : p.getProjectKey() + "-" + i.getIssueNumber());
            m.put("issueTitle", i == null ? null : i.getTitle()); m.put("projectId", e.getProjectId()); m.put("projectName", p == null ? "Deleted project" : p.getName());
            if (withPerson) { m.put("empId", e.getEmpId()); m.put("person", names.getOrDefault(e.getEmpId(), "Former member")); }
            out.add(m);
        }
        return out;
    }

    private Map<Integer, String> nameMap(Long companyId, Collection<Integer> empIds) {
        if (empIds.isEmpty()) return Map.of();
        return users.findAllByCompanyIdAndEmpIdIn(companyId, empIds).stream().collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
    }

    public List<Map<String, Object>> week(Long companyId, int empId, LocalDate start) {
        return rows(companyId, entries.findByCompanyIdAndEmpIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(companyId, empId, start, start.plusDays(6)), false);
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) throw new IllegalArgumentException("Choose a valid date range.");
        if (to.toEpochDay() - from.toEpochDay() > 366) throw new IllegalArgumentException("Choose a range of at most a year.");
    }

    /** Totals per person, per project and per day. onlyEmpId limits it to one person. */
    public Map<String, Object> summary(Long companyId, LocalDate from, LocalDate to, Integer onlyEmpId, Long projectId) {
        checkRange(from, to);
        List<TimeEntry> list = entries.findByCompanyIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(companyId, from, to).stream()
                .filter(e -> onlyEmpId == null || e.getEmpId().equals(onlyEmpId)).filter(e -> projectId == null || e.getProjectId().equals(projectId)).toList();
        Map<Integer, String> names = nameMap(companyId, list.stream().map(TimeEntry::getEmpId).collect(Collectors.toSet()));
        Map<Long, Project> ps = projectsOf(companyId);
        Map<Integer, Integer> byPerson = new TreeMap<>(); Map<Long, Integer> byProject = new TreeMap<>(); Map<String, Integer> byDay = new TreeMap<>();
        for (TimeEntry e : list) { byPerson.merge(e.getEmpId(), e.getMinutes(), Integer::sum); byProject.merge(e.getProjectId(), e.getMinutes(), Integer::sum); byDay.merge(e.getWorkDate().toString(), e.getMinutes(), Integer::sum); }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalMinutes", list.stream().mapToInt(TimeEntry::getMinutes).sum());
        out.put("byPerson", byPerson.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .map(en -> Map.of("empId", en.getKey(), "name", names.getOrDefault(en.getKey(), "Former member"), "minutes", en.getValue())).toList());
        out.put("byProject", byProject.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .map(en -> Map.of("projectId", en.getKey(), "name", ps.containsKey(en.getKey()) ? ps.get(en.getKey()).getName() : "Deleted project", "minutes", en.getValue())).toList());
        out.put("byDay", byDay.entrySet().stream().map(en -> Map.of("date", en.getKey(), "minutes", en.getValue())).toList());
        return out;
    }

    /** CSV of everything in the range, for payroll or invoicing in another tool. */
    public String exportCsv(Long companyId, LocalDate from, LocalDate to, Integer onlyEmpId) {
        checkRange(from, to);
        List<TimeEntry> list = entries.findByCompanyIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(companyId, from, to).stream().filter(e -> onlyEmpId == null || e.getEmpId().equals(onlyEmpId)).toList();
        StringBuilder sb = new StringBuilder("Date,Person,EmpId,Project,Task,Hours,Note\n");
        for (Map<String, Object> r : rows(companyId, list, true)) {
            sb.append(r.get("date")).append(',').append(csv(r.get("person"))).append(',').append(r.get("empId")).append(',').append(csv(r.get("projectName"))).append(',')
              .append(csv(r.get("issueKey") == null ? "" : r.get("issueKey") + " " + r.get("issueTitle"))).append(',').append(String.format(Locale.ROOT, "%.2f", ((Integer) r.get("minutes")) / 60.0)).append(',').append(csv(r.get("note"))).append('\n');
        }
        return sb.toString();
    }

    /** Spreadsheet formulas in a cell would run when opened, so cells starting with = + - @ are made plain text. */
    private static String csv(Object v) {
        String s = v == null ? "" : String.valueOf(v);
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    // ---- workload ----------------------------------------------------------------------------------------------

    /** Open work per person: how much, what is late, what is due this week, and hours logged in the last 7 days. */
    public Map<String, Object> workload(Long companyId, Long projectId) {
        LocalDate today = LocalDate.now();
        List<Issue> open = issues.findByCompanyIdAndStatusNot(companyId, IssueStatus.DONE).stream().filter(i -> projectId == null || projectId.equals(i.getProjectId())).toList();
        Map<Integer, int[]> acc = new TreeMap<>(); // open, points, overdue, dueSoon
        int unassigned = 0;
        for (Issue i : open) {
            if (i.getAssigneeEmpId() == null) { unassigned++; continue; }
            int[] a = acc.computeIfAbsent(i.getAssigneeEmpId(), k -> new int[4]);
            a[0]++; a[1] += i.getStoryPoints() == null ? 0 : i.getStoryPoints();
            if (i.getDueDate() != null && i.getDueDate().isBefore(today)) a[2]++;
            else if (i.getDueDate() != null && !i.getDueDate().isAfter(today.plusDays(7))) a[3]++;
        }
        Map<Integer, Integer> logged = new HashMap<>();
        for (TimeEntry e : entries.findByCompanyIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(companyId, today.minusDays(6), today)) {
            if (projectId == null || projectId.equals(e.getProjectId())) logged.merge(e.getEmpId(), e.getMinutes(), Integer::sum);
        }
        Set<Integer> ids = new TreeSet<>(acc.keySet()); ids.addAll(logged.keySet());
        Map<Integer, String> names = nameMap(companyId, ids);
        List<Map<String, Object>> people = new ArrayList<>();
        for (Integer id : ids) {
            int[] a = acc.getOrDefault(id, new int[4]);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("empId", id); m.put("name", names.getOrDefault(id, "Former member")); m.put("open", a[0]); m.put("points", a[1]);
            m.put("overdue", a[2]); m.put("dueSoon", a[3]); m.put("loggedMinutes7d", logged.getOrDefault(id, 0));
            people.add(m);
        }
        people.sort((x, y) -> ((Integer) y.get("open")) - ((Integer) x.get("open")));
        return Map.of("people", people, "unassigned", unassigned, "openTotal", open.size());
    }

    // ---- roadmap -----------------------------------------------------------------------------------------------

    public List<Map<String, Object>> roadmap(Long companyId) {
        Map<Long, List<Issue>> bySprint = issues.findByCompanyIdAndSprintIdIsNotNull(companyId).stream().collect(Collectors.groupingBy(Issue::getSprintId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Project p : projects.findByCompanyIdOrderByNameAsc(companyId)) {
            if (p.getStatus() != ProjectStatus.ACTIVE) continue;
            List<Map<String, Object>> sp = new ArrayList<>();
            for (Sprint s : sprints.findByCompanyIdAndProjectIdOrderByIdAsc(companyId, p.getId())) {
                List<Issue> its = bySprint.getOrDefault(s.getId(), List.of());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getId()); m.put("name", s.getName()); m.put("goal", s.getGoal()); m.put("status", s.getStatus().name());
                m.put("startDate", s.getStartDate() == null ? null : s.getStartDate().toString()); m.put("endDate", s.getEndDate() == null ? null : s.getEndDate().toString());
                m.put("issues", its.size()); m.put("done", its.stream().filter(i -> i.getStatus() == IssueStatus.DONE).count());
                m.put("points", its.stream().mapToInt(i -> i.getStoryPoints() == null ? 0 : i.getStoryPoints()).sum());
                sp.add(m);
            }
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("id", p.getId()); pm.put("key", p.getProjectKey()); pm.put("name", p.getName()); pm.put("sprints", sp);
            out.add(pm);
        }
        return out;
    }
}
