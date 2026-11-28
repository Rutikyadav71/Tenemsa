package com.tenemsa.platform.reports.service;

import com.tenemsa.platform.attendance.model.Attendance;
import com.tenemsa.platform.attendance.repository.AttendanceRepository;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.helpdesk.model.Asset;
import com.tenemsa.platform.helpdesk.model.Ticket;
import com.tenemsa.platform.helpdesk.repository.AssetRepository;
import com.tenemsa.platform.helpdesk.repository.TicketRepository;
import com.tenemsa.platform.leave.model.Leave;
import com.tenemsa.platform.leave.model.LeaveStatus;
import com.tenemsa.platform.leave.model.LeaveType;
import com.tenemsa.platform.leave.repository.LeaveRepository;
import com.tenemsa.platform.leave.repository.LeaveTypeRepository;
import com.tenemsa.platform.profile.model.UserProfile;
import com.tenemsa.platform.profile.repository.UserProfileRepository;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Ready-made HR reports and a full data export. Reports are plain tables, so the page can show them and the same rows can be downloaded as CSV.
 * Pay and personal (private profile) data are never included: reports are for managing the business, not for looking people up.
 */
@Service
public class ReportService {

    public record Table(String key, String title, String note, List<String> columns, List<List<String>> rows) {}
    public record Info(String key, String title, String description, boolean usesRange, boolean usesYear) {}

    public static final List<Info> CATALOG = List.of(
            new Info("headcount", "Headcount", "People by department, role and status, plus joiners per month.", false, false),
            new Info("people", "People roster", "Everyone with role, department, job title, manager and start date.", false, false),
            new Info("leave", "Leave summary", "Approved and pending days per person and leave type for a year.", false, true),
            new Info("attendance", "Attendance summary", "Days present, late, absent and hours per person in a date range.", true, false),
            new Info("helpdesk", "Helpdesk", "Tickets raised in a date range by category, with how long they took to resolve.", true, false),
            new Info("assets", "Assets", "The whole asset register with who holds each item.", false, false));

    private static final int MAX_DAYS = 400;

    private final UserRepository users; private final UserProfileRepository profiles; private final LeaveRepository leaves; private final LeaveTypeRepository leaveTypes;
    private final AttendanceRepository attendance; private final TicketRepository tickets; private final AssetRepository assets;

    public ReportService(UserRepository users, UserProfileRepository profiles, LeaveRepository leaves, LeaveTypeRepository leaveTypes, AttendanceRepository attendance, TicketRepository tickets, AssetRepository assets) {
        this.users = users; this.profiles = profiles; this.leaves = leaves; this.leaveTypes = leaveTypes; this.attendance = attendance; this.tickets = tickets; this.assets = assets;
    }

    private static String s(Object o) { return o == null ? "" : String.valueOf(o); }
    private static String num(double d) { return String.format(Locale.ROOT, "%.1f", d); }
    private static String label(String v) { return v == null || v.isEmpty() ? "" : v.charAt(0) + v.substring(1).toLowerCase().replace('_', ' '); }

    private static void range(LocalDate from, LocalDate to) {
        if (from == null || to == null) throw new IllegalArgumentException("Choose a start and an end date.");
        if (to.isBefore(from)) throw new IllegalArgumentException("The end date can't be before the start date.");
        if (ChronoUnit.DAYS.between(from, to) > MAX_DAYS) throw new IllegalArgumentException("Choose a range of at most " + MAX_DAYS + " days.");
    }

    public Table run(Long companyId, String key, LocalDate from, LocalDate to, Integer year) {
        return switch (key == null ? "" : key) {
            case "headcount" -> headcount(companyId);
            case "people" -> people(companyId);
            case "leave" -> leave(companyId, year == null ? LocalDate.now().getYear() : year);
            case "attendance" -> attendanceReport(companyId, from, to);
            case "helpdesk" -> helpdesk(companyId, from, to);
            case "assets" -> assetReport(companyId);
            default -> throw new IllegalArgumentException("That report doesn't exist.");
        };
    }

    // ---- reports ----
    private Table headcount(Long companyId) {
        List<User> all = users.findAllByCompanyId(companyId);
        Map<String, long[]> byDept = new TreeMap<>(), byRole = new TreeMap<>();
        for (User u : all) {
            String d = u.getDepartment() == null || u.getDepartment().isBlank() ? "No department" : u.getDepartment();
            byDept.computeIfAbsent(d, k -> new long[2])[u.isFrozen() ? 1 : 0]++;
            byRole.computeIfAbsent(label(String.valueOf(u.getRole())), k -> new long[2])[u.isFrozen() ? 1 : 0]++;
        }
        Map<Long, UserProfile> prof = profiles.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));
        YearMonth now = YearMonth.now();
        Map<YearMonth, Long> joined = new TreeMap<>();
        for (int i = 11; i >= 0; i--) joined.put(now.minusMonths(i), 0L);
        for (User u : all) {
            UserProfile p = prof.get(u.getId());
            LocalDate d = p != null && p.getDateOfJoining() != null ? p.getDateOfJoining() : (u.getCreatedAt() == null ? null : u.getCreatedAt().toLocalDate());
            if (d != null) joined.computeIfPresent(YearMonth.from(d), (k, v) -> v + 1);
        }
        List<List<String>> rows = new ArrayList<>();
        byDept.forEach((k, v) -> rows.add(List.of("Department", k, String.valueOf(v[0]), String.valueOf(v[1]))));
        byRole.forEach((k, v) -> rows.add(List.of("Role", k, String.valueOf(v[0]), String.valueOf(v[1]))));
        joined.forEach((k, v) -> rows.add(List.of("Joined in", k.toString(), String.valueOf(v), "")));
        return new Table("headcount", "Headcount", "Active people and people who have left, by department and role; joiners for the last 12 months.", List.of("Group", "Name", "Active", "Left"), rows);
    }

    private List<List<String>> peopleRows(Long companyId) {
        List<User> all = users.findAllByCompanyId(companyId);
        Map<Long, UserProfile> prof = profiles.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));
        Map<Long, String> names = all.stream().collect(Collectors.toMap(User::getId, User::getName, (a, b) -> a));
        List<List<String>> rows = new ArrayList<>();
        for (User u : all.stream().sorted(Comparator.comparing(u -> u.getEmpId() == null ? 0 : u.getEmpId())).toList()) {
            UserProfile p = prof.get(u.getId());
            rows.add(List.of(s(u.getEmpId()), u.getName(), u.getEmail(), label(String.valueOf(u.getRole())), s(u.getDepartment()), p == null ? "" : s(p.getJobTitle()),
                    p == null ? "" : label(p.getEmploymentType()), p == null ? "" : s(p.getDateOfJoining()), p == null || p.getReportsToUserId() == null ? "" : s(names.get(p.getReportsToUserId())), u.isFrozen() ? "Left" : "Active"));
        }
        return rows;
    }
    private static final List<String> PEOPLE_COLS = List.of("Emp ID", "Name", "Email", "Role", "Department", "Job title", "Employment", "Joined", "Reports to", "Status");

    private Table people(Long companyId) { return new Table("people", "People roster", "Work details only: no pay and no private profile data.", PEOPLE_COLS, peopleRows(companyId)); }

    private Table leave(Long companyId, int year) {
        Map<Long, String> types = leaveTypes.findByCompanyIdOrderBySortOrderAscIdAsc(companyId).stream().collect(Collectors.toMap(LeaveType::getId, LeaveType::getName, (a, b) -> a, LinkedHashMap::new));
        Map<Integer, String> names = users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null).collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
        Map<String, double[]> acc = new TreeMap<>();
        for (Leave l : leaves.findByCompanyId(companyId)) {
            if (l.getStartDate().getYear() != year || (l.getStatus() != LeaveStatus.APPROVED && l.getStatus() != LeaveStatus.PENDING)) continue;
            double days = l.getDays() != null ? l.getDays() : ChronoUnit.DAYS.between(l.getStartDate(), l.getEndDate()) + 1;
            String type = l.getLeaveTypeId() == null ? "Not categorised" : types.getOrDefault(l.getLeaveTypeId(), "Removed type");
            String key = names.getOrDefault(l.getEmpId(), "Former member") + "\u0000" + l.getEmpId() + "\u0000" + type;
            acc.computeIfAbsent(key, k -> new double[2])[l.getStatus() == LeaveStatus.APPROVED ? 0 : 1] += days;
        }
        List<List<String>> rows = new ArrayList<>();
        acc.forEach((k, v) -> { String[] p = k.split("\u0000"); rows.add(List.of(p[0], p[1], p[2], num(v[0]), num(v[1]))); });
        return new Table("leave", "Leave summary " + year, "Leave that starts in " + year + ".", List.of("Person", "Emp ID", "Leave type", "Approved days", "Pending days"), rows);
    }

    private Table attendanceReport(Long companyId, LocalDate from, LocalDate to) {
        range(from, to);
        Map<Integer, String> names = users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null).collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
        Map<Integer, List<Attendance>> by = attendance.findByCompanyIdAndDateBetween(companyId, from, to).stream().collect(Collectors.groupingBy(Attendance::getEmpId, TreeMap::new, Collectors.toList()));
        List<List<String>> rows = new ArrayList<>();
        by.forEach((emp, list) -> {
            long present = list.stream().filter(a -> a.getStatus().name().equals("PRESENT")).count(), late = list.stream().filter(a -> a.getStatus().name().equals("LATE")).count();
            long half = list.stream().filter(a -> a.getStatus().name().equals("HALF_DAY")).count(), absent = list.stream().filter(a -> a.getStatus().name().equals("ABSENT")).count();
            long onLeave = list.stream().filter(a -> a.getStatus().name().equals("ON_LEAVE")).count();
            double hours = list.stream().mapToDouble(a -> a.getWorkHours() == null ? 0 : a.getWorkHours()).sum();
            rows.add(List.of(names.getOrDefault(emp, "Former member"), String.valueOf(emp), String.valueOf(present), String.valueOf(late), String.valueOf(half), String.valueOf(absent), String.valueOf(onLeave), num(hours)));
        });
        return new Table("attendance", "Attendance summary", from + " to " + to + ". Weekends and holidays are not counted as absences.", List.of("Person", "Emp ID", "Present", "Late", "Half day", "Absent", "On leave", "Hours"), rows);
    }

    private Table helpdesk(Long companyId, LocalDate from, LocalDate to) {
        range(from, to);
        List<Ticket> list = tickets.findByCompanyIdOrderByIdDesc(companyId).stream().filter(t -> !t.getCreatedAt().toLocalDate().isBefore(from) && !t.getCreatedAt().toLocalDate().isAfter(to)).toList();
        Map<String, List<Ticket>> by = list.stream().collect(Collectors.groupingBy(Ticket::getCategory, TreeMap::new, Collectors.toList()));
        List<List<String>> rows = new ArrayList<>();
        by.forEach((cat, ts) -> {
            long open = ts.stream().filter(t -> !"RESOLVED".equals(t.getStatus()) && !"CLOSED".equals(t.getStatus())).count();
            double avg = ts.stream().filter(t -> t.getResolvedAt() != null).mapToLong(t -> Duration.between(t.getCreatedAt(), t.getResolvedAt()).toMinutes()).average().orElse(-1);
            rows.add(List.of(label(cat), String.valueOf(ts.size()), String.valueOf(open), String.valueOf(ts.size() - open), avg < 0 ? "" : num(avg / 60.0)));
        });
        return new Table("helpdesk", "Helpdesk", from + " to " + to + ".", List.of("Category", "Raised", "Still open", "Resolved or closed", "Average hours to resolve"), rows);
    }

    private List<List<String>> assetRows(Long companyId) {
        Map<Integer, String> names = users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null).collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
        List<List<String>> rows = new ArrayList<>();
        for (Asset a : assets.findByCompanyIdOrderByIdDesc(companyId))
            rows.add(List.of(a.getTag(), a.getName(), label(a.getCategory()), s(a.getSerialNumber()), s(a.getPurchaseDate()), s(a.getWarrantyUntil()), label(a.getStatus()), a.getAssignedEmpId() == null ? "" : names.getOrDefault(a.getAssignedEmpId(), "Former member")));
        return rows;
    }
    private static final List<String> ASSET_COLS = List.of("Tag", "Name", "Category", "Serial number", "Purchased", "Warranty until", "Status", "Held by");

    private Table assetReport(Long companyId) { return new Table("assets", "Assets", "Every item in the register.", ASSET_COLS, assetRows(companyId)); }

    // ---- CSV ----
    /** Cells starting with = + - @ would run as formulas when opened in a spreadsheet, so they are made plain text. */
    static String cell(String v) {
        String s = v == null ? "" : v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    public static String toCsv(List<String> columns, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder("﻿");
        sb.append(columns.stream().map(ReportService::cell).collect(Collectors.joining(","))).append("\r\n");
        for (List<String> r : rows) sb.append(r.stream().map(ReportService::cell).collect(Collectors.joining(","))).append("\r\n");
        return sb.toString();
    }

    public String csv(Table t) { return toCsv(t.columns(), t.rows()); }

    /** Everything the company would want to take with them, as one zip of CSV files. Pay, passwords and private profile data stay out. */
    public byte[] exportAll(Long companyId) throws IOException {
        LocalDate today = LocalDate.now();
        Map<String, String> files = new LinkedHashMap<>();
        files.put("people.csv", toCsv(PEOPLE_COLS, peopleRows(companyId)));
        Table lv = leave(companyId, today.getYear()), lvPrev = leave(companyId, today.getYear() - 1);
        List<List<String>> lr = new ArrayList<>(lvPrev.rows()); lr.addAll(lv.rows());
        files.put("leave-summary.csv", toCsv(lv.columns(), lr));
        Map<Integer, String> names = users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null).collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
        List<List<String>> att = new ArrayList<>();
        for (Attendance a : attendance.findByCompanyIdAndDateBetween(companyId, today.minusDays(365), today))
            att.add(List.of(s(a.getDate()), String.valueOf(a.getEmpId()), names.getOrDefault(a.getEmpId(), "Former member"), s(a.getStatus()), s(a.getCheckIn()), s(a.getCheckOut()), a.getWorkHours() == null ? "" : num(a.getWorkHours())));
        files.put("attendance-last-12-months.csv", toCsv(List.of("Date", "Emp ID", "Person", "Status", "Check in", "Check out", "Hours"), att));
        List<List<String>> tk = new ArrayList<>();
        for (Ticket t : tickets.findByCompanyIdOrderByIdDesc(companyId))
            tk.add(List.of(String.valueOf(t.getId()), s(t.getCreatedAt()), names.getOrDefault(t.getRequesterEmpId(), "Former member"), label(t.getCategory()), label(t.getPriority()), label(t.getStatus()), t.getAssigneeEmpId() == null ? "" : names.getOrDefault(t.getAssigneeEmpId(), "Former member"), t.getSubject()));
        files.put("helpdesk-tickets.csv", toCsv(List.of("Ticket", "Raised", "Requester", "Category", "Priority", "Status", "Assignee", "Subject"), tk));
        files.put("assets.csv", toCsv(ASSET_COLS, assetRows(companyId)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> e : files.entrySet()) { zip.putNextEntry(new ZipEntry(e.getKey())); zip.write(e.getValue().getBytes(StandardCharsets.UTF_8)); zip.closeEntry(); }
        }
        return out.toByteArray();
    }
}
