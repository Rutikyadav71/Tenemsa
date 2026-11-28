package com.tenemsa.platform.payroll.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * An employee's monthly pay components (basic, HRA, special, other) plus tax regime, declared annual amount and professional tax exemption.
 * Scoped by company_id; payroll runs read it to build payslips.
 */
@Entity
@Table(name = "salary_structures")
public class SalaryStructure {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "basic_monthly", nullable = false) private Double basicMonthly;
    @Column(name = "hra_monthly", nullable = false) private Double hraMonthly;
    @Column(name = "special_monthly", nullable = false) private Double specialMonthly;
    @Column(name = "other_monthly", nullable = false) private Double otherMonthly;
    @Column(name = "regime", nullable = false, length = 3) private String regime;
    @Column(name = "declared_annual", nullable = false) private Double declaredAnnual;
    @Column(name = "pt_exempt", nullable = false) private boolean ptExempt;
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public Double getBasicMonthly() { return basicMonthly; } public void setBasicMonthly(Double v) { basicMonthly = v; }
    public Double getHraMonthly() { return hraMonthly; } public void setHraMonthly(Double v) { hraMonthly = v; }
    public Double getSpecialMonthly() { return specialMonthly; } public void setSpecialMonthly(Double v) { specialMonthly = v; }
    public Double getOtherMonthly() { return otherMonthly; } public void setOtherMonthly(Double v) { otherMonthly = v; }
    public String getRegime() { return regime; } public void setRegime(String v) { regime = v; }
    public Double getDeclaredAnnual() { return declaredAnnual; } public void setDeclaredAnnual(Double v) { declaredAnnual = v; }
    public boolean isPtExempt() { return ptExempt; } public void setPtExempt(boolean v) { ptExempt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
