package com.tenemsa.platform.payroll.service;

import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.leave.model.Leave;
import com.tenemsa.platform.leave.model.LeaveStatus;
import com.tenemsa.platform.leave.model.LeaveType;
import com.tenemsa.platform.leave.repository.LeaveRepository;
import com.tenemsa.platform.leave.repository.LeaveTypeRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.attendance.model.Attendance;
import com.tenemsa.platform.attendance.model.AttendanceStatus;
import com.tenemsa.platform.attendance.repository.AttendanceRepository;
import com.tenemsa.platform.org.model.EmployeeExit;
import com.tenemsa.platform.org.repository.EmployeeExitRepository;
import com.tenemsa.platform.payroll.model.PayrollRun;
import com.tenemsa.platform.payroll.model.PayrollSettings;
import com.tenemsa.platform.payroll.model.Payslip;
import com.tenemsa.platform.payroll.model.SalaryStructure;
import com.tenemsa.platform.payroll.repository.PayrollRunRepository;
import com.tenemsa.platform.payroll.repository.PayrollSettingsRepository;
import com.tenemsa.platform.payroll.repository.PayslipRepository;
import com.tenemsa.platform.payroll.repository.SalaryStructureRepository;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Pay;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Result;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Rules;
import com.tenemsa.platform.profile.model.UserProfile;
import com.tenemsa.platform.profile.repository.UserProfileRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Monthly payroll for Indian companies: salary structures, a draft run per month that can be adjusted, then finalised so employees can see their payslip.
 * Money is held as rounded doubles (2 decimals); see {@link PayrollCalculator} for what is and isn't calculated.
 */
@Service
public class PayrollService {

    public static final Set<String> PT_MODES = Set.of("NONE", "MAHARASHTRA", "FIXED");
    private static final double MAX_MONTHLY = 10_000_000, MAX_DECLARED = 5_000_000;

    public record SettingsInput(Boolean pfEnabled, Double pfCeiling, Double pfRate, Boolean esiEnabled, Double esiLimit, Double esiEmployeeRate, Double esiEmployerRate, String ptMode, Double ptFixed, Boolean lopForAbsence) {}
    public record StructureInput(Double basic, Double hra, Double special, Double other, String regime, Double declaredAnnual, Boolean ptExempt) {}

    private final PayrollSettingsRepository settingsRepo; private final SalaryStructureRepository structures; private final PayrollRunRepository runs; private final PayslipRepository slips;
    private final UserRepository users; private final UserProfileRepository profiles; private final AttendanceRepository attendance; private final EmployeeExitRepository exits; private final LeaveRepository leaves; private final LeaveTypeRepository leaveTypes; private final NotificationService notifications;

    public PayrollService(PayrollSettingsRepository settingsRepo, SalaryStructureRepository structures, PayrollRunRepository runs, PayslipRepository slips, UserRepository users,
                          UserProfileRepository profiles, AttendanceRepository attendance, EmployeeExitRepository exits, LeaveRepository leaves, LeaveTypeRepository leaveTypes, NotificationService notifications) {
        this.settingsRepo = settingsRepo; this.structures = structures; this.runs = runs; this.slips = slips; this.users = users; this.profiles = profiles; this.attendance = attendance; this.exits = exits; this.leaves = leaves; this.leaveTypes = leaveTypes; this.notifications = notifications;
    }

    // ---- settings ----
    @Transactional
    public PayrollSettings settings(Long companyId) {
        return settingsRepo.findByCompanyId(companyId).orElseGet(() -> {
            PayrollSettings s = new PayrollSettings();
            s.setCompanyId(companyId); s.setPfEnabled(true); s.setPfCeiling(25_000.0); s.setPfRate(12.0); s.setEsiEnabled(true); s.setEsiLimit(21_000.0);
            s.setEsiEmployeeRate(0.75); s.setEsiEmployerRate(3.25); s.setPtMode("NONE"); s.setPtFixed(0.0);
            return settingsRepo.save(s);
        });
    }

    private static double range(Double v, double min, double max, String what) {
        if (v == null || v.isNaN() || v < min || v > max) throw new IllegalArgumentException(what + " must be between " + min + " and " + max + ".");
        return v;
    }

    @Transactional
    public PayrollSettings updateSettings(Long companyId, SettingsInput in) {
        PayrollSettings s = settings(companyId);
        if (in.pfEnabled() != null) s.setPfEnabled(in.pfEnabled());
        if (in.pfCeiling() != null) s.setPfCeiling(range(in.pfCeiling(), 0, 1_000_000, "The PF wage ceiling"));
        if (in.pfRate() != null) s.setPfRate(range(in.pfRate(), 0, 30, "The PF rate"));
        if (in.esiEnabled() != null) s.setEsiEnabled(in.esiEnabled());
        if (in.esiLimit() != null) s.setEsiLimit(range(in.esiLimit(), 0, 1_000_000, "The ESI wage limit"));
        if (in.esiEmployeeRate() != null) s.setEsiEmployeeRate(range(in.esiEmployeeRate(), 0, 20, "The ESI employee rate"));
        if (in.esiEmployerRate() != null) s.setEsiEmployerRate(range(in.esiEmployerRate(), 0, 20, "The ESI employer rate"));
        if (in.ptMode() != null) { String m = in.ptMode().toUpperCase(); if (!PT_MODES.contains(m)) throw new IllegalArgumentException("Choose none, Maharashtra or a fixed amount for professional tax."); s.setPtMode(m); }
        if (in.ptFixed() != null) s.setPtFixed(range(in.ptFixed(), 0, 10_000, "The fixed professional tax"));
        if (in.lopForAbsence() != null) s.setLopForAbsence(in.lopForAbsence());
        s.setUpdatedAt(LocalDateTime.now());
        return settingsRepo.save(s);
    }

    private static Rules rules(PayrollSettings s) { return new Rules(s.isPfEnabled(), s.getPfCeiling(), s.getPfRate(), s.isEsiEnabled(), s.getEsiLimit(), s.getEsiEmployeeRate(), s.getEsiEmployerRate(), s.getPtMode(), s.getPtFixed()); }
    private static Pay pay(SalaryStructure x) { return new Pay(x.getBasicMonthly(), x.getHraMonthly(), x.getSpecialMonthly(), x.getOtherMonthly(), x.getRegime(), x.getDeclaredAnnual(), x.isPtExempt()); }

    // ---- structures ----
    @Transactional
    public SalaryStructure saveStructure(Long companyId, int empId, StructureInput in) {
        User u = users.findByCompanyIdAndEmpId(companyId, empId).orElseThrow(() -> new IllegalArgumentException("That person is not in your company."));
        SalaryStructure x = structures.findByCompanyIdAndEmpId(companyId, empId).orElseGet(() -> { SalaryStructure n = new SalaryStructure(); n.setCompanyId(companyId); n.setEmpId(empId); return n; });
        x.setBasicMonthly(range(in.basic(), 1, MAX_MONTHLY, "Basic pay"));
        x.setHraMonthly(range(in.hra() == null ? 0.0 : in.hra(), 0, MAX_MONTHLY, "HRA"));
        x.setSpecialMonthly(range(in.special() == null ? 0.0 : in.special(), 0, MAX_MONTHLY, "Special allowance"));
        x.setOtherMonthly(range(in.other() == null ? 0.0 : in.other(), 0, MAX_MONTHLY, "Other allowances"));
        String regime = in.regime() == null ? "NEW" : in.regime().toUpperCase();
        if (!regime.equals("NEW") && !regime.equals("OLD")) throw new IllegalArgumentException("Choose the new or the old tax regime.");
        x.setRegime(regime);
        x.setDeclaredAnnual(range(in.declaredAnnual() == null ? 0.0 : in.declaredAnnual(), 0, MAX_DECLARED, "Declared deductions"));
        x.setPtExempt(Boolean.TRUE.equals(in.ptExempt()));
        x.setUpdatedAt(LocalDateTime.now());
        if (u.isFrozen()) throw new IllegalArgumentException(u.getName() + " is no longer active.");
        return structures.save(x);
    }

    private List<String> warnings(SalaryStructure x) {
        List<String> w = new ArrayList<>();
        if (x.getBasicMonthly() < 0.5 * (x.getBasicMonthly() + x.getHraMonthly() + x.getSpecialMonthly() + x.getOtherMonthly()) - 0.01)
            w.add("Basic is below 50% of total pay. Under the labour codes, 'wages' for PF and gratuity must be at least half of total remuneration, so check this with your accountant.");
        return w;
    }

    private Map<String, Object> resultMap(Result r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("gross", r.gross()); m.put("pfEmployee", r.pfEmployee()); m.put("esiEmployee", r.esiEmployee()); m.put("profTax", r.profTax()); m.put("tds", r.tds());
        m.put("totalDeductions", r.totalDeductions()); m.put("netPay", r.netPay()); m.put("pfEmployer", r.pfEmployer()); m.put("esiEmployer", r.esiEmployer()); m.put("edliAdmin", r.edliAdmin()); m.put("employerCost", r.employerCost());
        return m;
    }

    public List<Map<String, Object>> listStructures(Long companyId) {
        PayrollSettings s = settings(companyId);
        Map<Integer, SalaryStructure> by = structures.findByCompanyId(companyId).stream().collect(Collectors.toMap(SalaryStructure::getEmpId, x -> x, (a, b) -> a));
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null && !u.isFrozen()).sorted(Comparator.comparing(User::getEmpId)).toList()) {
            SalaryStructure x = by.get(u.getEmpId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("empId", u.getEmpId()); m.put("name", u.getName()); m.put("department", u.getDepartment()); m.put("hasStructure", x != null);
            if (x != null) {
                m.put("basic", x.getBasicMonthly()); m.put("hra", x.getHraMonthly()); m.put("special", x.getSpecialMonthly()); m.put("other", x.getOtherMonthly()); m.put("regime", x.getRegime());
                m.put("declaredAnnual", x.getDeclaredAnnual()); m.put("ptExempt", x.isPtExempt()); m.put("warnings", warnings(x));
                m.put("preview", resultMap(PayrollCalculator.monthly(pay(x), rules(s), today.lengthOfMonth(), today.lengthOfMonth(), today.getMonth())));
            }
            out.add(m);
        }
        return out;
    }

    // ---- runs ----
    private static YearMonth parse(String ym) {
        try { return YearMonth.parse(ym == null ? "" : ym.trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a month like 2026-11."); }
    }

    private double unpaidLeaveDays(Long companyId, int empId, YearMonth ym, Set<Long> unpaidTypes, List<Leave> all) {
        double days = 0;
        for (Leave l : all) {
            if (l.getEmpId() != empId || l.getStatus() != LeaveStatus.APPROVED || l.getLeaveTypeId() == null || !unpaidTypes.contains(l.getLeaveTypeId())) continue;
            LocalDate from = l.getStartDate().isBefore(ym.atDay(1)) ? ym.atDay(1) : l.getStartDate(), to = l.getEndDate().isAfter(ym.atEndOfMonth()) ? ym.atEndOfMonth() : l.getEndDate();
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) days++;
        }
        return days;
    }

    /** Absent days per employee for the month, from attendance: a full ABSENT day counts 1, a HALF_DAY counts 0.5. Weekends never count. */
    private Map<Integer, Double> absenceDays(Long companyId, YearMonth ym) {
        Map<Integer, Double> out = new HashMap<>();
        for (Attendance a : attendance.findByCompanyIdAndDateBetween(companyId, ym.atDay(1), ym.atEndOfMonth())) {
            if (a.getDate().getDayOfWeek() == DayOfWeek.SATURDAY || a.getDate().getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            double v = a.getStatus() == AttendanceStatus.ABSENT ? 1 : a.getStatus() == AttendanceStatus.HALF_DAY ? 0.5 : 0;
            if (v > 0) out.merge(a.getEmpId(), v, Double::sum);
        }
        return out;
    }

    private void fill(Payslip p, SalaryStructure x, PayrollSettings s, YearMonth ym, double lop) {
        int days = ym.lengthOfMonth();
        double paid = Math.max(0, days - lop);
        Result r = PayrollCalculator.monthly(pay(x), rules(s), paid, days, ym.getMonth());
        p.setDaysInPeriod(days); p.setLopDays(lop); p.setPaidDays(paid); p.setRegime(x.getRegime());
        p.setBasic(r.basic()); p.setHra(r.hra()); p.setSpecial(r.special()); p.setOther(r.other()); p.setGross(r.gross()); p.setPfEmployee(r.pfEmployee()); p.setEsiEmployee(r.esiEmployee());
        p.setProfTax(r.profTax()); p.setTds(r.tds()); p.setTotalDeductions(r.totalDeductions()); p.setNetPay(r.netPay()); p.setPfEmployer(r.pfEmployer()); p.setEsiEmployer(r.esiEmployer());
        p.setEdliAdmin(r.edliAdmin()); p.setEmployerCost(r.employerCost());
    }

    @Transactional
    public PayrollRun createRun(Long companyId, int by, String period) {
        YearMonth ym = parse(period);
        if (ym.isAfter(YearMonth.now().plusMonths(1))) throw new IllegalArgumentException("You can't run payroll more than a month ahead.");
        if (runs.existsByCompanyIdAndPeriodYm(companyId, ym.toString())) throw new IllegalArgumentException("Payroll for " + ym + " already exists.");
        PayrollSettings s = settings(companyId);
        Map<Integer, SalaryStructure> by2 = structures.findByCompanyId(companyId).stream().collect(Collectors.toMap(SalaryStructure::getEmpId, x -> x, (a, b) -> a));
        if (by2.isEmpty()) throw new IllegalArgumentException("Set up at least one salary structure first.");
        Set<Long> unpaid = leaveTypes.findByCompanyIdOrderBySortOrderAscIdAsc(companyId).stream().filter(t -> !t.isPaid()).map(LeaveType::getId).collect(Collectors.toSet());
        List<Leave> allLeaves = unpaid.isEmpty() ? List.of() : leaves.findByCompanyId(companyId);
        Map<Long, UserProfile> prof = profiles.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));

        PayrollRun run = new PayrollRun();
        run.setCompanyId(companyId); run.setPeriodYm(ym.toString()); run.setStatus("DRAFT"); run.setCreatedByEmpId(by);
        run = runs.save(run);
        int made = 0;
        // People who are leaving still get paid up to their last working day, even after their account is switched off.
        Map<Long, EmployeeExit> leaving = exits.findByCompanyId(companyId).stream().collect(Collectors.toMap(EmployeeExit::getUserId, e -> e, (a, b) -> a));
        Map<Integer, Double> absent = s.isLopForAbsence() ? absenceDays(companyId, ym) : Map.of();
        for (User u : users.findAllByCompanyId(companyId)) {
            EmployeeExit exit = leaving.get(u.getId());
            if (u.getEmpId() == null) continue;
            if (u.isFrozen() && (exit == null || exit.getLastWorkingDay().isBefore(ym.atDay(1)))) continue;
            if (exit != null && exit.getLastWorkingDay().isBefore(ym.atDay(1))) continue;
            SalaryStructure x = by2.get(u.getEmpId());
            if (x == null) continue;
            UserProfile up = prof.get(u.getId());
            LocalDate joined = up == null ? null : up.getDateOfJoining();
            if (joined != null && joined.isAfter(ym.atEndOfMonth())) continue;
            double lop = unpaidLeaveDays(companyId, u.getEmpId(), ym, unpaid, allLeaves);
            if (joined != null && !joined.isBefore(ym.atDay(1))) lop += joined.getDayOfMonth() - 1;
            lop += absent.getOrDefault(u.getEmpId(), 0.0);
            if (exit != null && exit.getLastWorkingDay().isBefore(ym.atEndOfMonth())) lop += ym.atEndOfMonth().getDayOfMonth() - exit.getLastWorkingDay().getDayOfMonth();
            lop = Math.min(lop, ym.lengthOfMonth());
            Payslip p = new Payslip();
            p.setRunId(run.getId()); p.setCompanyId(companyId); p.setEmpId(u.getEmpId()); p.setEmpName(u.getName());
            fill(p, x, s, ym, lop);
            slips.save(p); made++;
        }
        if (made == 0) throw new IllegalArgumentException("Nobody has a salary structure and was employed in " + ym + ".");
        return run;
    }

    private PayrollRun run(Long companyId, Long id) { return runs.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That payroll run no longer exists.")); }

    @Transactional
    public Payslip setLop(Long companyId, Long runId, Long slipId, double lop) {
        PayrollRun run = run(companyId, runId);
        if (!"DRAFT".equals(run.getStatus())) throw new IllegalArgumentException("This payroll is finalised and can't be changed.");
        Payslip p = slips.findByIdAndCompanyId(slipId, companyId).filter(x -> x.getRunId().equals(runId)).orElseThrow(() -> new IllegalArgumentException("That payslip no longer exists."));
        YearMonth ym = YearMonth.parse(run.getPeriodYm());
        if (Double.isNaN(lop) || lop < 0 || lop > ym.lengthOfMonth()) throw new IllegalArgumentException("Loss-of-pay days must be between 0 and " + ym.lengthOfMonth() + ".");
        SalaryStructure x = structures.findByCompanyIdAndEmpId(companyId, p.getEmpId()).orElseThrow(() -> new IllegalArgumentException("This person has no salary structure any more."));
        fill(p, x, settings(companyId), ym, Math.round(lop * 2) / 2.0);
        return slips.save(p);
    }

    @Transactional
    public PayrollRun finalise(Long companyId, Long id) {
        PayrollRun run = run(companyId, id);
        if (!"DRAFT".equals(run.getStatus())) throw new IllegalArgumentException("This payroll is already finalised.");
        run.setStatus("FINALISED"); run.setFinalisedAt(LocalDateTime.now());
        runs.save(run);
        List<Integer> emps = slips.findByCompanyIdAndRunIdOrderByEmpNameAsc(companyId, id).stream().map(Payslip::getEmpId).toList();
        try { notifications.sendInAppOnly(companyId, emps, "PAYSLIP", "Your payslip for " + run.getPeriodYm() + " is ready."); } catch (RuntimeException ignored) { /* best effort */ }
        return run;
    }

    @Transactional
    public void deleteRun(Long companyId, Long id) {
        PayrollRun run = run(companyId, id);
        if (!"DRAFT".equals(run.getStatus())) throw new IllegalArgumentException("A finalised payroll is a record and can't be deleted.");
        slips.deleteByCompanyIdAndRunId(companyId, id);
        runs.delete(run);
    }

    // ---- views ----
    private Map<String, Object> slipMap(Payslip p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId()); m.put("empId", p.getEmpId()); m.put("name", p.getEmpName()); m.put("daysInPeriod", p.getDaysInPeriod()); m.put("lopDays", p.getLopDays()); m.put("paidDays", p.getPaidDays());
        m.put("basic", p.getBasic()); m.put("hra", p.getHra()); m.put("special", p.getSpecial()); m.put("other", p.getOther()); m.put("gross", p.getGross());
        m.put("pfEmployee", p.getPfEmployee()); m.put("esiEmployee", p.getEsiEmployee()); m.put("profTax", p.getProfTax()); m.put("tds", p.getTds()); m.put("totalDeductions", p.getTotalDeductions()); m.put("netPay", p.getNetPay());
        m.put("pfEmployer", p.getPfEmployer()); m.put("esiEmployer", p.getEsiEmployer()); m.put("edliAdmin", p.getEdliAdmin()); m.put("employerCost", p.getEmployerCost()); m.put("regime", p.getRegime());
        return m;
    }

    private Map<String, Object> runMap(PayrollRun r, List<Payslip> ps) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId()); m.put("period", r.getPeriodYm()); m.put("status", r.getStatus()); m.put("createdAt", r.getCreatedAt().toString()); m.put("finalisedAt", r.getFinalisedAt() == null ? null : r.getFinalisedAt().toString());
        m.put("people", ps.size()); m.put("gross", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getGross).sum())); m.put("netPay", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getNetPay).sum()));
        m.put("employerCost", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getEmployerCost).sum()));
        return m;
    }

    public List<Map<String, Object>> listRuns(Long companyId) {
        Map<Long, List<Payslip>> by = new HashMap<>();
        List<PayrollRun> rs = runs.findByCompanyIdOrderByPeriodYmDesc(companyId);
        for (PayrollRun r : rs) by.put(r.getId(), slips.findByCompanyIdAndRunIdOrderByEmpNameAsc(companyId, r.getId()));
        return rs.stream().map(r -> runMap(r, by.get(r.getId()))).toList();
    }

    public Map<String, Object> runDetail(Long companyId, Long id) {
        PayrollRun r = run(companyId, id);
        List<Payslip> ps = slips.findByCompanyIdAndRunIdOrderByEmpNameAsc(companyId, id);
        Map<String, Object> m = new LinkedHashMap<>(runMap(r, ps));
        m.put("payslips", ps.stream().map(this::slipMap).toList());
        m.put("totals", Map.of("pfEmployee", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getPfEmployee).sum()), "pfEmployer", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getPfEmployer).sum()),
                "esi", PayrollCalculator.r2(ps.stream().mapToDouble(p -> p.getEsiEmployee() + p.getEsiEmployer()).sum()), "profTax", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getProfTax).sum()),
                "tds", PayrollCalculator.r2(ps.stream().mapToDouble(Payslip::getTds).sum())));
        Set<Integer> have = ps.stream().map(Payslip::getEmpId).collect(Collectors.toSet());
        m.put("missing", users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null && !u.isFrozen() && !have.contains(u.getEmpId())).map(User::getName).sorted().toList());
        return m;
    }

    public List<List<String>> registerRows(Long companyId, Long id) {
        run(companyId, id);
        List<List<String>> rows = new ArrayList<>();
        for (Payslip p : slips.findByCompanyIdAndRunIdOrderByEmpNameAsc(companyId, id))
            rows.add(List.of(String.valueOf(p.getEmpId()), p.getEmpName(), p.getRegime(), String.valueOf(p.getLopDays()), String.valueOf(p.getBasic()), String.valueOf(p.getHra()), String.valueOf(p.getSpecial()), String.valueOf(p.getOther()),
                    String.valueOf(p.getGross()), String.valueOf(p.getPfEmployee()), String.valueOf(p.getEsiEmployee()), String.valueOf(p.getProfTax()), String.valueOf(p.getTds()), String.valueOf(p.getTotalDeductions()),
                    String.valueOf(p.getNetPay()), String.valueOf(p.getPfEmployer()), String.valueOf(p.getEsiEmployer()), String.valueOf(p.getEdliAdmin()), String.valueOf(p.getEmployerCost())));
        return rows;
    }
    public static final List<String> REGISTER_COLS = List.of("Emp ID", "Name", "Regime", "LOP days", "Basic", "HRA", "Special", "Other", "Gross", "PF (employee)", "ESI (employee)", "Professional tax", "TDS", "Total deductions", "Net pay", "PF (employer)", "ESI (employer)", "EDLI and admin", "Employer cost");
    public String period(Long companyId, Long id) { return run(companyId, id).getPeriodYm(); }

    /** Payslips of finalised runs only, and only the person's own. */
    public List<Map<String, Object>> mine(Long companyId, int empId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Payslip p : slips.findByCompanyIdAndEmpIdOrderByIdDesc(companyId, empId)) {
            PayrollRun r = runs.findByIdAndCompanyId(p.getRunId(), companyId).orElse(null);
            if (r == null || !"FINALISED".equals(r.getStatus())) continue;
            Map<String, Object> m = slipMap(p); m.put("period", r.getPeriodYm()); out.add(m);
        }
        out.sort((a, b) -> String.valueOf(b.get("period")).compareTo(String.valueOf(a.get("period"))));
        return out;
    }

    public Map<String, Object> mineOne(Long companyId, int empId, Long slipId) {
        Payslip p = slips.findByIdAndCompanyId(slipId, companyId).orElseThrow(() -> new IllegalArgumentException("That payslip no longer exists."));
        if (p.getEmpId() != empId) throw new AccessDeniedException("You can only see your own payslips.");
        PayrollRun r = run(companyId, p.getRunId());
        if (!"FINALISED".equals(r.getStatus())) throw new IllegalArgumentException("That payslip isn't published yet.");
        Map<String, Object> m = slipMap(p); m.put("period", r.getPeriodYm()); return m;
    }
}
