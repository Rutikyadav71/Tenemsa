package com.tenemsa.platform.org.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A planned departure: who is leaving, their last working day and why. One row per person per company.
 * While ACTIVE the person keeps working and is still paid up to the last day; the daily sweep switches the
 * account off once that day has passed and marks the row COMPLETED. Always scope by company_id.
 */
@Entity
@Table(name = "employee_exits", uniqueConstraints = @UniqueConstraint(name = "uq_exit_user", columnNames = {"company_id", "user_id"}))
public class EmployeeExit {
    public static final String ACTIVE = "ACTIVE", COMPLETED = "COMPLETED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "last_working_day", nullable = false) private LocalDate lastWorkingDay;
    @Column(length = 300) private String reason;
    @Column(nullable = false, length = 10) private String status = ACTIVE;
    @Column(name = "created_by", length = 160) private String createdBy;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "completed_at") private LocalDateTime completedAt;

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getUserId() { return userId; } public void setUserId(Long v) { userId = v; }
    public LocalDate getLastWorkingDay() { return lastWorkingDay; } public void setLastWorkingDay(LocalDate v) { lastWorkingDay = v; }
    public String getReason() { return reason; } public void setReason(String v) { reason = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public String getCreatedBy() { return createdBy; } public void setCreatedBy(String v) { createdBy = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getCompletedAt() { return completedAt; } public void setCompletedAt(LocalDateTime v) { completedAt = v; }
}
