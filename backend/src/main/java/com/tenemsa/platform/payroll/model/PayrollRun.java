package com.tenemsa.platform.payroll.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One payroll run for a company and a month (periodYm, formatted yyyy-MM), with a status and who created it.
 * Its payslips point back to it by run_id; scope by company_id.
 */
@Entity
@Table(name = "payroll_runs")
public class PayrollRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "period_ym", nullable = false, length = 7) private String periodYm;
    @Column(name = "status", nullable = false, length = 10) private String status;
    @Column(name = "created_by_emp_id", nullable = false) private Integer createdByEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "finalised_at") private LocalDateTime finalisedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getPeriodYm() { return periodYm; } public void setPeriodYm(String v) { periodYm = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getCreatedByEmpId() { return createdByEmpId; } public void setCreatedByEmpId(Integer v) { createdByEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getFinalisedAt() { return finalisedAt; } public void setFinalisedAt(LocalDateTime v) { finalisedAt = v; }
}
