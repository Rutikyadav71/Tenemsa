package com.tenemsa.platform.leave.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.leave.model.Holiday;
import com.tenemsa.platform.leave.model.LeaveBalanceAdjustment;
import com.tenemsa.platform.leave.model.LeaveType;
import com.tenemsa.platform.leave.service.LeavePolicyService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Leave types, holidays and balances. Everyone can read types, holidays and their own balance; managing needs company:manage. */
@RestController
@RequestMapping("/api/leave-policy")
public class LeavePolicyController {

    private final LeavePolicyService service;
    private final AuthContext auth;
    private final UserRepository users;
    private final AuditService audit;

    public LeavePolicyController(LeavePolicyService service, AuthContext auth, UserRepository users, AuditService audit) {
        this.service = service; this.auth = auth; this.users = users; this.audit = audit;
    }

    private Integer myEmpId() {
        return users.findByEmailAndCompanyId(auth.currentEmail(), auth.currentCompanyId()).map(u -> u.getEmpId()).orElse(null);
    }

    /** Self always; another person only for people who may see everyone's leave. */
    private int targetEmp(Integer requested) {
        Integer me = myEmpId();
        if (requested == null || requested.equals(me)) {
            if (me == null) throw new IllegalArgumentException("Your account has no employee ID.");
            return me;
        }
        if (!auth.hasAuthority("leave:view:any") && !auth.hasAuthority("leave:approve:any")) throw new AccessDeniedException("You can only see your own leave balance.");
        if (!users.existsByCompanyIdAndEmpId(auth.currentCompanyId(), requested)) throw new IllegalArgumentException("That person is not in your company.");
        return requested;
    }

    private static Map<String, Object> typeRow(LeaveType t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId()); m.put("name", t.getName()); m.put("daysPerYear", t.getDaysPerYear()); m.put("carryForwardMax", t.getCarryForwardMax());
        m.put("unlimited", t.isUnlimited()); m.put("paid", t.isPaid()); m.put("active", t.isActive()); m.put("color", t.getColor());
        return m;
    }

    private static Map<String, Object> holidayRow(Holiday h) { return Map.of("id", h.getId(), "date", h.getDate().toString(), "name", h.getName()); }

    @GetMapping("/types")
    public List<Map<String, Object>> types(@RequestParam(defaultValue = "false") boolean all) {
        boolean manage = all && auth.hasAuthority("company:manage");
        return service.typesFor(auth.currentCompanyId(), manage).stream().map(LeavePolicyController::typeRow).toList();
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/types")
    public ResponseEntity<?> createType(@RequestBody LeavePolicyService.TypeRequest r) {
        LeaveType t = service.createType(auth.currentCompanyId(), r);
        audit.recordCurrent(AuditAction.LEAVE_POLICY_CHANGED, "LEAVE_TYPE", String.valueOf(t.getId()), "Added leave type " + t.getName());
        return ResponseEntity.status(201).body(typeRow(t));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/types/{id}")
    public Map<String, Object> updateType(@PathVariable Long id, @RequestBody LeavePolicyService.TypeRequest r) {
        LeaveType t = service.updateType(auth.currentCompanyId(), id, r);
        audit.recordCurrent(AuditAction.LEAVE_POLICY_CHANGED, "LEAVE_TYPE", String.valueOf(id), "Changed leave type " + t.getName());
        return typeRow(t);
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @DeleteMapping("/types/{id}")
    public Map<String, Object> removeType(@PathVariable Long id) {
        String result = service.removeType(auth.currentCompanyId(), id);
        audit.recordCurrent(AuditAction.LEAVE_POLICY_CHANGED, "LEAVE_TYPE", String.valueOf(id), "Leave type " + result);
        return Map.of("result", result);
    }

    @GetMapping("/holidays")
    public List<Map<String, Object>> holidays(@RequestParam(required = false) Integer year) {
        return service.holidaysIn(auth.currentCompanyId(), year == null ? LocalDate.now().getYear() : year).stream().map(LeavePolicyController::holidayRow).toList();
    }

    public record HolidayRequest(String date, String name) {}

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/holidays")
    public ResponseEntity<?> addHoliday(@RequestBody HolidayRequest r) {
        LocalDate d;
        try { d = LocalDate.parse(r.date() == null ? "" : r.date().trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose the holiday date."); }
        Holiday h = service.addHoliday(auth.currentCompanyId(), d, r.name());
        audit.recordCurrent(AuditAction.HOLIDAY_CHANGED, "HOLIDAY", String.valueOf(h.getId()), "Added holiday " + h.getName() + " on " + h.getDate());
        return ResponseEntity.status(201).body(holidayRow(h));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @DeleteMapping("/holidays/{id}")
    public Map<String, Object> removeHoliday(@PathVariable Long id) {
        Holiday h = service.removeHoliday(auth.currentCompanyId(), id);
        audit.recordCurrent(AuditAction.HOLIDAY_CHANGED, "HOLIDAY", String.valueOf(id), "Removed holiday " + h.getName() + " on " + h.getDate());
        return Map.of("ok", true);
    }

    @GetMapping("/balance")
    public Map<String, Object> balance(@RequestParam(required = false) Integer empId, @RequestParam(required = false) Integer year) {
        int emp = targetEmp(empId);
        int y = year == null ? LocalDate.now().getYear() : year;
        return Map.of("empId", emp, "year", y, "lines", service.balance(auth.currentCompanyId(), emp, y));
    }

    /** Live check used by the apply form: working days, what is left, and whether it fits. */
    @GetMapping("/preview")
    public LeavePolicyService.Preview preview(@RequestParam(required = false) Integer empId, @RequestParam Long leaveTypeId,
                                              @RequestParam String start, @RequestParam String end) {
        int emp = targetEmp(empId);
        try { return service.preview(auth.currentCompanyId(), emp, leaveTypeId, LocalDate.parse(start), LocalDate.parse(end), null); }
        catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("Choose valid dates."); }
    }

    public record AdjustRequest(Integer empId, Long leaveTypeId, Integer year, Double days, String reason) {}

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping("/balance/adjust")
    public ResponseEntity<?> adjust(@RequestBody AdjustRequest r) {
        if (r.empId() == null || r.leaveTypeId() == null || r.days() == null) throw new IllegalArgumentException("Choose the person, the leave type and the number of days.");
        Long companyId = auth.currentCompanyId();
        if (!users.existsByCompanyIdAndEmpId(companyId, r.empId())) throw new IllegalArgumentException("That person is not in your company.");
        int year = r.year() == null ? LocalDate.now().getYear() : r.year();
        LeaveBalanceAdjustment a = service.adjust(companyId, r.empId(), r.leaveTypeId(), year, r.days(), r.reason(), auth.currentEmail());
        audit.recordCurrent(AuditAction.LEAVE_BALANCE_ADJUSTED, "USER", String.valueOf(r.empId()),
                (r.days() > 0 ? "Added " : "Deducted ") + Math.abs(r.days()) + " leave days for employee " + r.empId() + " (" + a.getReason() + ")");
        return ResponseEntity.status(201).body(Map.of("id", a.getId()));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @GetMapping("/balance/adjustments")
    public List<Map<String, Object>> adjustments(@RequestParam Integer empId) {
        return service.recentAdjustments(auth.currentCompanyId(), empId).stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId()); m.put("leaveTypeId", a.getLeaveTypeId()); m.put("year", a.getBalanceYear()); m.put("days", a.getDays());
            m.put("reason", a.getReason()); m.put("by", a.getCreatedBy()); m.put("at", a.getCreatedAt());
            return m;
        }).toList();
    }
}
