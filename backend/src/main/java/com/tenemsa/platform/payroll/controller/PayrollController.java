package com.tenemsa.platform.payroll.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.payroll.model.PayrollRun;
import com.tenemsa.platform.payroll.model.PayrollSettings;
import com.tenemsa.platform.payroll.service.PayrollService;
import com.tenemsa.platform.reports.service.ReportService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Payroll is run by people who can manage the company; everyone else sees only their own published payslips. */
@RestController
@RequestMapping("/api/payroll")
public class PayrollController {

    private static final String ADMIN = "hasAuthority('company:manage')";

    private final PayrollService svc; private final AuthContext auth; private final UserRepository users; private final AuditService audit;

    public PayrollController(PayrollService svc, AuthContext auth, UserRepository users, AuditService audit) { this.svc = svc; this.auth = auth; this.users = users; this.audit = audit; }

    private Long company() { return auth.currentCompanyId(); }
    private int me() {
        Integer id = users.findByEmailAndCompanyId(auth.currentEmail(), company()).map(u -> u.getEmpId()).orElse(null);
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }
    private void log(String type, Object id, String text) { audit.recordCurrent(AuditAction.PAYROLL_CHANGED, type, String.valueOf(id), text); }

    private static Map<String, Object> settingsMap(PayrollSettings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pfEnabled", s.isPfEnabled()); m.put("pfCeiling", s.getPfCeiling()); m.put("pfRate", s.getPfRate()); m.put("esiEnabled", s.isEsiEnabled()); m.put("esiLimit", s.getEsiLimit());
        m.put("esiEmployeeRate", s.getEsiEmployeeRate()); m.put("esiEmployerRate", s.getEsiEmployerRate()); m.put("ptMode", s.getPtMode()); m.put("ptFixed", s.getPtFixed()); m.put("lopForAbsence", s.isLopForAbsence());
        return m;
    }

    @PreAuthorize(ADMIN) @GetMapping("/settings")
    public Map<String, Object> settings() { return settingsMap(svc.settings(company())); }

    @PreAuthorize(ADMIN) @PutMapping("/settings")
    public Map<String, Object> updateSettings(@RequestBody PayrollService.SettingsInput in) { PayrollSettings s = svc.updateSettings(company(), in); log("SETTINGS", "settings", "Changed the payroll rates"); return settingsMap(s); }

    @PreAuthorize(ADMIN) @GetMapping("/structures")
    public List<Map<String, Object>> structures() { return svc.listStructures(company()); }

    @PreAuthorize(ADMIN) @PutMapping("/structures/{empId}")
    public Map<String, Object> saveStructure(@PathVariable int empId, @RequestBody PayrollService.StructureInput in) {
        svc.saveStructure(company(), empId, in); log("STRUCTURE", empId, "Changed the salary structure of employee " + empId);
        return svc.listStructures(company()).stream().filter(m -> Integer.valueOf(empId).equals(m.get("empId"))).findFirst().orElse(Map.of());
    }

    @PreAuthorize(ADMIN) @GetMapping("/runs")
    public List<Map<String, Object>> runs() { return svc.listRuns(company()); }

    public record RunRequest(String period) {}
    @PreAuthorize(ADMIN) @PostMapping("/runs")
    public ResponseEntity<?> createRun(@RequestBody RunRequest r) { PayrollRun run = svc.createRun(company(), me(), r.period()); log("RUN", run.getId(), "Prepared payroll for " + run.getPeriodYm()); return ResponseEntity.status(201).body(Map.of("id", run.getId())); }

    @PreAuthorize(ADMIN) @GetMapping("/runs/{id}")
    public Map<String, Object> run(@PathVariable Long id) { return svc.runDetail(company(), id); }

    public record LopRequest(Double lopDays) {}
    @PreAuthorize(ADMIN) @PutMapping("/runs/{id}/payslips/{slipId}")
    public Map<String, Object> setLop(@PathVariable Long id, @PathVariable Long slipId, @RequestBody LopRequest r) {
        svc.setLop(company(), id, slipId, r.lopDays() == null ? Double.NaN : r.lopDays()); log("RUN", id, "Changed loss-of-pay days on a payslip"); return svc.runDetail(company(), id);
    }

    @PreAuthorize(ADMIN) @PostMapping("/runs/{id}/finalise")
    public Map<String, Object> finalise(@PathVariable Long id) { PayrollRun r = svc.finalise(company(), id); log("RUN", id, "Finalised payroll for " + r.getPeriodYm()); return svc.runDetail(company(), id); }

    @PreAuthorize(ADMIN) @DeleteMapping("/runs/{id}")
    public Map<String, Object> deleteRun(@PathVariable Long id) { svc.deleteRun(company(), id); log("RUN", id, "Deleted a draft payroll"); return Map.of("ok", true); }

    @PreAuthorize(ADMIN) @GetMapping(value = "/runs/{id}/csv", produces = "text/csv")
    public ResponseEntity<byte[]> csv(@PathVariable Long id) {
        String period = svc.period(company(), id);
        String csv = ReportService.toCsv(PayrollService.REGISTER_COLS, svc.registerRows(company(), id));
        log("RUN", id, "Downloaded the payroll register for " + period);
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8)).header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"payroll-" + period + ".csv\"").body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/my")
    public List<Map<String, Object>> mine() { return svc.mine(company(), me()); }

    @GetMapping("/my/{slipId}")
    public Map<String, Object> mineOne(@PathVariable Long slipId) { return svc.mineOne(company(), me(), slipId); }
}
