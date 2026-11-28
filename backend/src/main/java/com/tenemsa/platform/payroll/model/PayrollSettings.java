package com.tenemsa.platform.payroll.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A company's statutory payroll settings: PF and ESI switches, ceilings and rates, and the professional tax mode and fixed amount.
 * One row per company; scope by company_id.
 */
@Entity
@Table(name = "payroll_settings")
public class PayrollSettings {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "pf_enabled", nullable = false) private boolean pfEnabled;
    @Column(name = "pf_ceiling", nullable = false) private Double pfCeiling;
    @Column(name = "pf_rate", nullable = false) private Double pfRate;
    @Column(name = "esi_enabled", nullable = false) private boolean esiEnabled;
    @Column(name = "esi_limit", nullable = false) private Double esiLimit;
    @Column(name = "esi_employee_rate", nullable = false) private Double esiEmployeeRate;
    @Column(name = "esi_employer_rate", nullable = false) private Double esiEmployerRate;
    @Column(name = "pt_mode", nullable = false, length = 12) private String ptMode;
    @Column(name = "pt_fixed", nullable = false) private Double ptFixed;
    /** When on, days marked ABSENT (and half of each HALF_DAY) in the attendance records count as loss of pay. Off by default. */
    @Column(name = "lop_for_absence", nullable = false) private boolean lopForAbsence;
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public boolean isLopForAbsence() { return lopForAbsence; } public void setLopForAbsence(boolean v) { lopForAbsence = v; }
    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public boolean isPfEnabled() { return pfEnabled; } public void setPfEnabled(boolean v) { pfEnabled = v; }
    public Double getPfCeiling() { return pfCeiling; } public void setPfCeiling(Double v) { pfCeiling = v; }
    public Double getPfRate() { return pfRate; } public void setPfRate(Double v) { pfRate = v; }
    public boolean isEsiEnabled() { return esiEnabled; } public void setEsiEnabled(boolean v) { esiEnabled = v; }
    public Double getEsiLimit() { return esiLimit; } public void setEsiLimit(Double v) { esiLimit = v; }
    public Double getEsiEmployeeRate() { return esiEmployeeRate; } public void setEsiEmployeeRate(Double v) { esiEmployeeRate = v; }
    public Double getEsiEmployerRate() { return esiEmployerRate; } public void setEsiEmployerRate(Double v) { esiEmployerRate = v; }
    public String getPtMode() { return ptMode; } public void setPtMode(String v) { ptMode = v; }
    public Double getPtFixed() { return ptFixed; } public void setPtFixed(Double v) { ptFixed = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
