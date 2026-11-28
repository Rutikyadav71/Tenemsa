package com.tenemsa.platform.leave.service;

import com.tenemsa.platform.leave.model.*;
import com.tenemsa.platform.leave.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Leave types, the holiday calendar and each person's yearly balance.
 *
 * Balances are computed, not stored: allowance + carry-forward + adjustments - approved - pending. That keeps them
 * correct when a request is approved, rejected or removed, with nothing to keep in step. Working days are Monday to
 * Friday minus the company's holidays.
 */
@Service
public class LeavePolicyService {

    public record Line(Long leaveTypeId, String name, String color, boolean unlimited, boolean paid, double allowance, double carriedForward,
                       double adjustments, double used, double pending, Double available) {}
    public record Preview(double days, Double available, boolean unlimited, boolean fits, String problem) {}

    private final LeaveTypeRepository types;
    private final HolidayRepository holidays;
    private final LeaveBalanceAdjustmentRepository adjustments;
    private final LeaveRepository leaves;

    public LeavePolicyService(LeaveTypeRepository types, HolidayRepository holidays, LeaveBalanceAdjustmentRepository adjustments, LeaveRepository leaves) {
        this.types = types; this.holidays = holidays; this.adjustments = adjustments; this.leaves = leaves;
    }

    // ---- types -------------------------------------------------------------------------------------------------

    /** A new company starts with sensible leave types, created the first time anyone asks. */
    @Transactional
    public List<LeaveType> typesFor(Long companyId, boolean includeInactive) {
        if (types.countByCompanyId(companyId) == 0) {
            seed(companyId, "Annual Leave", 18, 5, false, true, "#5B5BD6", 1);
            seed(companyId, "Sick Leave", 8, 0, false, true, "#dc2626", 2);
            seed(companyId, "Casual Leave", 6, 0, false, true, "#0d9488", 3);
            seed(companyId, "Unpaid Leave", 0, 0, true, false, "#6b7280", 4);
        }
        return types.findByCompanyIdOrderBySortOrderAscIdAsc(companyId).stream().filter(t -> includeInactive || t.isActive()).toList();
    }

    private void seed(Long companyId, String name, double days, double carry, boolean unlimited, boolean paid, String color, int order) {
        LeaveType t = new LeaveType();
        t.setCompanyId(companyId); t.setName(name); t.setDaysPerYear(days); t.setCarryForwardMax(carry);
        t.setUnlimited(unlimited); t.setPaid(paid); t.setColor(color); t.setSortOrder(order);
        types.save(t);
    }

    public record TypeRequest(String name, Double daysPerYear, Double carryForwardMax, Boolean unlimited, Boolean paid, Boolean active, String color) {}

    private static void apply(LeaveType t, TypeRequest r, boolean creating) {
        if (r.name() != null || creating) {
            String name = r.name() == null ? "" : r.name().trim().replaceAll("\\s+", " ");
            if (name.length() < 2 || name.length() > 40) throw new IllegalArgumentException("The leave type name needs 2 to 40 characters.");
            t.setName(name);
        }
        boolean unlimited = r.unlimited() != null ? r.unlimited() : t.isUnlimited();
        t.setUnlimited(unlimited);
        double days = r.daysPerYear() != null ? r.daysPerYear() : t.getDaysPerYear();
        double carry = r.carryForwardMax() != null ? r.carryForwardMax() : t.getCarryForwardMax();
        if (days < 0 || days > 365) throw new IllegalArgumentException("Days per year must be between 0 and 365.");
        if (carry < 0 || carry > 365) throw new IllegalArgumentException("Carry-forward must be between 0 and 365 days.");
        t.setDaysPerYear(unlimited ? 0 : days);
        t.setCarryForwardMax(unlimited ? 0 : carry);
        if (r.paid() != null) t.setPaid(r.paid());
        if (r.active() != null) t.setActive(r.active());
        if (r.color() != null) {
            String c = r.color().trim();
            if (!c.isEmpty() && !c.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Choose a valid colour.");
            t.setColor(c.isEmpty() ? null : c);
        }
    }

    @Transactional
    public LeaveType createType(Long companyId, TypeRequest r) {
        typesFor(companyId, true);
        LeaveType t = new LeaveType();
        t.setCompanyId(companyId);
        apply(t, r, true);
        if (types.existsByCompanyIdAndNameIgnoreCase(companyId, t.getName())) throw new IllegalArgumentException("There is already a leave type called " + t.getName() + ".");
        t.setSortOrder((int) types.countByCompanyId(companyId) + 1);
        return types.save(t);
    }

    @Transactional
    public LeaveType updateType(Long companyId, Long id, TypeRequest r) {
        LeaveType t = types.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That leave type no longer exists."));
        String before = t.getName();
        apply(t, r, false);
        if (!before.equalsIgnoreCase(t.getName()) && types.existsByCompanyIdAndNameIgnoreCase(companyId, t.getName())) throw new IllegalArgumentException("There is already a leave type called " + t.getName() + ".");
        return types.save(t);
    }

    /** Types that have been used keep their history, so they are switched off instead of deleted. */
    @Transactional
    public String removeType(Long companyId, Long id) {
        LeaveType t = types.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That leave type no longer exists."));
        boolean used = leaves.findByCompanyId(companyId).stream().anyMatch(l -> id.equals(l.getLeaveTypeId()));
        if (used) { t.setActive(false); types.save(t); return "deactivated"; }
        types.delete(t);
        return "deleted";
    }

    // ---- holidays ----------------------------------------------------------------------------------------------

    public List<Holiday> holidaysIn(Long companyId, int year) {
        return holidays.findByCompanyIdAndDateBetweenOrderByDateAsc(companyId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    @Transactional
    public Holiday addHoliday(Long companyId, LocalDate date, String name) {
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (date == null) throw new IllegalArgumentException("Choose the holiday date.");
        int y = LocalDate.now().getYear();
        if (date.getYear() < y - 1 || date.getYear() > y + 3) throw new IllegalArgumentException("Choose a date between " + (y - 1) + " and " + (y + 3) + ".");
        if (n.length() < 2 || n.length() > 80) throw new IllegalArgumentException("The holiday name needs 2 to 80 characters.");
        if (holidays.existsByCompanyIdAndDate(companyId, date)) throw new IllegalArgumentException("There is already a holiday on " + date + ".");
        Holiday h = new Holiday();
        h.setCompanyId(companyId); h.setDate(date); h.setName(n);
        return holidays.save(h);
    }

    @Transactional
    public Holiday removeHoliday(Long companyId, Long id) {
        Holiday h = holidays.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That holiday no longer exists."));
        holidays.delete(h);
        return h;
    }

    // ---- working days ------------------------------------------------------------------------------------------

    private Set<LocalDate> holidaySet(Long companyId, LocalDate from, LocalDate to) {
        return holidays.findByCompanyIdAndDateBetweenOrderByDateAsc(companyId, from, to).stream().map(Holiday::getDate).collect(Collectors.toSet());
    }

    /** Company holidays between two dates (weekends are handled by the callers). Used to keep attendance in step with leave. */
    public Set<LocalDate> holidayDates(Long companyId, LocalDate from, LocalDate to) { return holidaySet(companyId, from, to); }

    static double countWorking(LocalDate a, LocalDate b, Set<LocalDate> off) {
        if (b.isBefore(a)) return 0;
        double n = 0;
        for (LocalDate d = a; !d.isAfter(b); d = d.plusDays(1)) {
            DayOfWeek w = d.getDayOfWeek();
            if (w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY && !off.contains(d)) n++;
        }
        return n;
    }

    public double workingDays(Long companyId, LocalDate start, LocalDate end) {
        return countWorking(start, end, holidaySet(companyId, start, end));
    }

    // ---- balances ----------------------------------------------------------------------------------------------

    private static double within(Leave l, int year, Set<LocalDate> off) {
        LocalDate a = l.getStartDate().isBefore(LocalDate.of(year, 1, 1)) ? LocalDate.of(year, 1, 1) : l.getStartDate();
        LocalDate b = l.getEndDate().isAfter(LocalDate.of(year, 12, 31)) ? LocalDate.of(year, 12, 31) : l.getEndDate();
        return countWorking(a, b, off);
    }

    private double sum(List<Leave> mine, Long typeId, LeaveStatus status, int year, Set<LocalDate> off) {
        return mine.stream().filter(l -> typeId.equals(l.getLeaveTypeId()) && l.getStatus() == status)
                .mapToDouble(l -> within(l, year, off)).sum();
    }

    public List<Line> balance(Long companyId, int empId, int year) {
        List<LeaveType> all = typesFor(companyId, false);
        List<Leave> mine = leaves.findByCompanyIdAndEmpId(companyId, empId);
        Set<LocalDate> off = holidaySet(companyId, LocalDate.of(year - 1, 1, 1), LocalDate.of(year, 12, 31));
        List<LeaveBalanceAdjustment> adj = adjustments.findByCompanyIdAndEmpIdAndBalanceYearBetween(companyId, empId, year - 1, year);
        List<Line> out = new ArrayList<>();
        for (LeaveType t : all) {
            double adjThis = adj.stream().filter(a -> a.getBalanceYear() == year && t.getId().equals(a.getLeaveTypeId())).mapToDouble(LeaveBalanceAdjustment::getDays).sum();
            double carry = 0;
            // Nothing carries into the year in which the type was created: there was no earlier allowance to have left over.
            if (!t.isUnlimited() && t.getCarryForwardMax() > 0 && t.getCreatedAt().getYear() < year) {
                double adjPrev = adj.stream().filter(a -> a.getBalanceYear() == year - 1 && t.getId().equals(a.getLeaveTypeId())).mapToDouble(LeaveBalanceAdjustment::getDays).sum();
                double leftLastYear = t.getDaysPerYear() + adjPrev - sum(mine, t.getId(), LeaveStatus.APPROVED, year - 1, off);
                carry = Math.min(t.getCarryForwardMax(), Math.max(0, leftLastYear));
            }
            double used = sum(mine, t.getId(), LeaveStatus.APPROVED, year, off);
            double pending = sum(mine, t.getId(), LeaveStatus.PENDING, year, off);
            Double available = t.isUnlimited() ? null : t.getDaysPerYear() + carry + adjThis - used - pending;
            out.add(new Line(t.getId(), t.getName(), t.getColor(), t.isUnlimited(), t.isPaid(), t.getDaysPerYear(), carry, adjThis, used, pending, available));
        }
        return out;
    }

    /** Checks a request before it is saved. Returns how many working days it would use; throws a plain-language reason when it cannot go ahead. */
    public Preview preview(Long companyId, int empId, Long leaveTypeId, LocalDate start, LocalDate end, Integer ignoreLeaveId) {
        if (start == null || end == null) return new Preview(0, null, false, false, "Choose the first and last day.");
        if (end.isBefore(start)) return new Preview(0, null, false, false, "The last day can't be before the first day.");
        if (end.toEpochDay() - start.toEpochDay() > 366) return new Preview(0, null, false, false, "A single request can cover at most a year.");
        LeaveType t = types.findByIdAndCompanyId(leaveTypeId, companyId).filter(LeaveType::isActive).orElse(null);
        if (t == null) return new Preview(0, null, false, false, "Choose a leave type.");
        double days = workingDays(companyId, start, end);
        if (days == 0) return new Preview(0, null, t.isUnlimited(), false, "Those dates are weekends or holidays, so there is nothing to take.");
        for (Leave l : leaves.findByCompanyIdAndEmpId(companyId, empId)) {
            if (ignoreLeaveId != null && l.getId() == ignoreLeaveId) continue;
            if (l.getStatus() != LeaveStatus.REJECTED && !l.getStartDate().isAfter(end) && !l.getEndDate().isBefore(start)) {
                return new Preview(days, null, t.isUnlimited(), false, "This overlaps your " + l.getStatus().name().toLowerCase() + " leave from " + l.getStartDate() + " to " + l.getEndDate() + ".");
            }
        }
        if (t.isUnlimited()) return new Preview(days, null, true, true, null);
        Double worstAvailable = null;
        for (int y = start.getYear(); y <= end.getYear(); y++) {
            LocalDate a = start.getYear() == y ? start : LocalDate.of(y, 1, 1), b = end.getYear() == y ? end : LocalDate.of(y, 12, 31);
            double need = workingDays(companyId, a, b);
            Double avail = balance(companyId, empId, y).stream().filter(l -> l.leaveTypeId().equals(t.getId())).map(Line::available).findFirst().orElse(null);
            if (avail != null && (worstAvailable == null || avail < worstAvailable)) worstAvailable = avail;
            if (avail != null && need > avail + 1e-9) {
                return new Preview(days, avail, false, false, "You have " + trim(Math.max(0, avail)) + " day" + (avail == 1 ? "" : "s") + " of " + t.getName() + " left for " + y + " but this needs " + trim(need) + ".");
            }
        }
        return new Preview(days, worstAvailable, false, true, null);
    }

    private static String trim(double d) { return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d); }

    @Transactional
    public LeaveBalanceAdjustment adjust(Long companyId, int empId, Long typeId, int year, double days, String reason, String by) {
        types.findByIdAndCompanyId(typeId, companyId).orElseThrow(() -> new IllegalArgumentException("Choose a leave type."));
        int y = LocalDate.now().getYear();
        if (year < y - 1 || year > y + 1) throw new IllegalArgumentException("Choose " + (y - 1) + ", " + y + " or " + (y + 1) + ".");
        if (days == 0 || Math.abs(days) > 365) throw new IllegalArgumentException("Enter a number of days other than 0 (up to 365, minus to deduct).");
        String r = reason == null ? "" : reason.trim();
        if (r.length() < 3 || r.length() > 200) throw new IllegalArgumentException("Give a short reason (3 to 200 characters).");
        LeaveBalanceAdjustment a = new LeaveBalanceAdjustment();
        a.setCompanyId(companyId); a.setEmpId(empId); a.setLeaveTypeId(typeId); a.setBalanceYear(year); a.setDays(days); a.setReason(r); a.setCreatedBy(by);
        return adjustments.save(a);
    }

    public List<LeaveBalanceAdjustment> recentAdjustments(Long companyId, int empId) {
        return adjustments.findTop50ByCompanyIdAndEmpIdOrderByCreatedAtDesc(companyId, empId);
    }
}
