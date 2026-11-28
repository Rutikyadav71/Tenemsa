package com.tenemsa.platform.payroll.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One employee's computed payslip inside a payroll run, scoped by company_id.
 * Holds days and loss-of-pay days, the earnings split, PF, ESI, professional tax and TDS deductions, and the resulting net pay.
 */
@Entity
@Table(name = "payslips")
public class Payslip {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "run_id", nullable = false) private Long runId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "emp_name", nullable = false, length = 120) private String empName;
    @Column(name = "days_in_period", nullable = false) private Integer daysInPeriod;
    @Column(name = "lop_days", nullable = false) private Double lopDays;
    @Column(name = "paid_days", nullable = false) private Double paidDays;
    @Column(name = "basic", nullable = false) private Double basic;
    @Column(name = "hra", nullable = false) private Double hra;
    @Column(name = "special", nullable = false) private Double special;
    @Column(name = "other", nullable = false) private Double other;
    @Column(name = "gross", nullable = false) private Double gross;
    @Column(name = "pf_employee", nullable = false) private Double pfEmployee;
    @Column(name = "esi_employee", nullable = false) private Double esiEmployee;
    @Column(name = "prof_tax", nullable = false) private Double profTax;
    @Column(name = "tds", nullable = false) private Double tds;
    @Column(name = "total_deductions", nullable = false) private Double totalDeductions;
    @Column(name = "net_pay", nullable = false) private Double netPay;
    @Column(name = "pf_employer", nullable = false) private Double pfEmployer;
    @Column(name = "esi_employer", nullable = false) private Double esiEmployer;
    @Column(name = "edli_admin", nullable = false) private Double edliAdmin;
    @Column(name = "employer_cost", nullable = false) private Double employerCost;
    @Column(name = "regime", nullable = false, length = 3) private String regime;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getRunId() { return runId; } public void setRunId(Long v) { runId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public String getEmpName() { return empName; } public void setEmpName(String v) { empName = v; }
    public Integer getDaysInPeriod() { return daysInPeriod; } public void setDaysInPeriod(Integer v) { daysInPeriod = v; }
    public Double getLopDays() { return lopDays; } public void setLopDays(Double v) { lopDays = v; }
    public Double getPaidDays() { return paidDays; } public void setPaidDays(Double v) { paidDays = v; }
    public Double getBasic() { return basic; } public void setBasic(Double v) { basic = v; }
    public Double getHra() { return hra; } public void setHra(Double v) { hra = v; }
    public Double getSpecial() { return special; } public void setSpecial(Double v) { special = v; }
    public Double getOther() { return other; } public void setOther(Double v) { other = v; }
    public Double getGross() { return gross; } public void setGross(Double v) { gross = v; }
    public Double getPfEmployee() { return pfEmployee; } public void setPfEmployee(Double v) { pfEmployee = v; }
    public Double getEsiEmployee() { return esiEmployee; } public void setEsiEmployee(Double v) { esiEmployee = v; }
    public Double getProfTax() { return profTax; } public void setProfTax(Double v) { profTax = v; }
    public Double getTds() { return tds; } public void setTds(Double v) { tds = v; }
    public Double getTotalDeductions() { return totalDeductions; } public void setTotalDeductions(Double v) { totalDeductions = v; }
    public Double getNetPay() { return netPay; } public void setNetPay(Double v) { netPay = v; }
    public Double getPfEmployer() { return pfEmployer; } public void setPfEmployer(Double v) { pfEmployer = v; }
    public Double getEsiEmployer() { return esiEmployer; } public void setEsiEmployer(Double v) { esiEmployer = v; }
    public Double getEdliAdmin() { return edliAdmin; } public void setEdliAdmin(Double v) { edliAdmin = v; }
    public Double getEmployerCost() { return employerCost; } public void setEmployerCost(Double v) { employerCost = v; }
    public String getRegime() { return regime; } public void setRegime(String v) { regime = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
