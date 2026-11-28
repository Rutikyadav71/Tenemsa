package com.tenemsa.platform.leave.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A manual change to one person's balance for one leave type and year: a grant, a correction or a deduction. */
@Entity
@Table(name = "leave_balance_adjustments")
public class LeaveBalanceAdjustment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "emp_id", nullable = false) private int empId;
    @Column(name = "leave_type_id", nullable = false) private Long leaveTypeId;
    @Column(name = "balance_year", nullable = false) private int balanceYear;
    @Column(nullable = false) private double days;
    @Column(nullable = false, length = 200) private String reason;
    @Column(name = "created_by", nullable = false, length = 255) private String createdBy;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public int getEmpId() { return empId; } public void setEmpId(int v) { empId = v; }
    public Long getLeaveTypeId() { return leaveTypeId; } public void setLeaveTypeId(Long v) { leaveTypeId = v; }
    public int getBalanceYear() { return balanceYear; } public void setBalanceYear(int v) { balanceYear = v; }
    public double getDays() { return days; } public void setDays(double v) { days = v; }
    public String getReason() { return reason; } public void setReason(String v) { reason = v; }
    public String getCreatedBy() { return createdBy; } public void setCreatedBy(String v) { createdBy = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
