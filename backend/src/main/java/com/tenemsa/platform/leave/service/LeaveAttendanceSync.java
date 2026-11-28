package com.tenemsa.platform.leave.service;

import com.tenemsa.platform.attendance.model.Attendance;
import com.tenemsa.platform.attendance.model.AttendanceStatus;
import com.tenemsa.platform.attendance.repository.AttendanceRepository;
import com.tenemsa.platform.leave.model.Leave;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps attendance in step with leave. When a request is approved, every working day in it (not weekends, not company
 * holidays) is marked ON_LEAVE; when the approval is withdrawn or the request is deleted, only the rows this class
 * created are removed. A day where the person already checked in is never overwritten. Rows made here carry
 * {@code markedBy = "leave:<id>"} so they can be told apart from rows a person or manager created.
 */
@Service
public class LeaveAttendanceSync {

    private final AttendanceRepository attendance;
    private final LeavePolicyService policy;

    public LeaveAttendanceSync(AttendanceRepository attendance, LeavePolicyService policy) {
        this.attendance = attendance; this.policy = policy;
    }

    static String tag(Leave l) { return "leave:" + l.getId(); }

    /** Marks the working days of an approved leave as ON_LEAVE. Safe to call twice. */
    public void apply(Leave l) {
        Set<LocalDate> off = policy.holidayDates(l.getCompanyId(), l.getStartDate(), l.getEndDate());
        for (LocalDate d = l.getStartDate(); !d.isAfter(l.getEndDate()); d = d.plusDays(1)) {
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY || off.contains(d)) continue;
            Optional<Attendance> existing = attendance.findByCompanyIdAndEmpIdAndDate(l.getCompanyId(), l.getEmpId(), d);
            Attendance a = existing.orElseGet(Attendance::new);
            if (existing.isPresent() && (a.getCheckIn() != null || a.getStatus() != AttendanceStatus.ABSENT && a.getStatus() != AttendanceStatus.ON_LEAVE)) continue;
            a.setCompanyId(l.getCompanyId()); a.setEmpId(l.getEmpId()); a.setDate(d);
            a.setStatus(AttendanceStatus.ON_LEAVE); a.setMarkedBy(tag(l)); a.setNotes("Approved leave");
            attendance.save(a);
        }
    }

    /** Removes the ON_LEAVE rows that {@link #apply} created for this request. */
    public void remove(Leave l) {
        attendance.findByCompanyIdAndEmpIdAndDateBetween(l.getCompanyId(), l.getEmpId(), l.getStartDate(), l.getEndDate()).stream()
                .filter(a -> a.getStatus() == AttendanceStatus.ON_LEAVE && tag(l).equals(a.getMarkedBy()))
                .forEach(attendance::delete);
    }
}
