package com.tenemsa.platform.reports.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.reports.service.ReportService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** HR reports for admins and HR; the full company export is for people who can manage the company. */
@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAnyAuthority('company:manage','user:update')")
public class ReportController {

    private final ReportService reports; private final AuthContext auth; private final AuditService audit;

    public ReportController(ReportService reports, AuthContext auth, AuditService audit) { this.reports = reports; this.auth = auth; this.audit = audit; }

    private static LocalDate date(String s) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid date."); }
    }

    @GetMapping
    public List<ReportService.Info> catalog() { return ReportService.CATALOG; }

    @GetMapping("/{key}")
    public ReportService.Table run(@PathVariable String key, @RequestParam(required = false) String from, @RequestParam(required = false) String to, @RequestParam(required = false) Integer year) {
        return reports.run(auth.currentCompanyId(), key, date(from), date(to), year);
    }

    @GetMapping(value = "/{key}/csv", produces = "text/csv")
    public ResponseEntity<byte[]> csv(@PathVariable String key, @RequestParam(required = false) String from, @RequestParam(required = false) String to, @RequestParam(required = false) Integer year) {
        ReportService.Table t = reports.run(auth.currentCompanyId(), key, date(from), date(to), year);
        audit.recordCurrent(AuditAction.REPORT_EXPORTED, "REPORT", key, "Downloaded the " + t.title() + " report");
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + key + ".csv\"").body(reports.csv(t).getBytes(StandardCharsets.UTF_8));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @GetMapping(value = "/export/all", produces = "application/zip")
    public ResponseEntity<byte[]> exportAll() throws IOException {
        byte[] zip = reports.exportAll(auth.currentCompanyId());
        audit.recordCurrent(AuditAction.REPORT_EXPORTED, "EXPORT", "all", "Downloaded the full company data export");
        String stamp = LocalDateTime.now().toLocalDate().toString();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"company-export-" + stamp + ".zip\"").body(zip);
    }
}
