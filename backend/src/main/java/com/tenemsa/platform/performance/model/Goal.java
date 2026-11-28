package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A goal owned by one employee, with period label, due date, visibility, status and progress.
 * parentGoalId links it to a higher goal; scope by company_id.
 */
@Entity
@Table(name = "goals")
public class Goal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "owner_emp_id", nullable = false) private Integer ownerEmpId;
    @Column(name = "title", nullable = false, length = 160) private String title;
    @Column(name = "description", length = 1000) private String description;
    @Column(name = "period_label", nullable = false, length = 20) private String periodLabel;
    @Column(name = "due_date") private LocalDate dueDate;
    @Column(name = "parent_goal_id") private Long parentGoalId;
    @Column(name = "visibility", nullable = false, length = 10) private String visibility;
    @Column(name = "status", nullable = false, length = 12) private String status;
    @Column(name = "progress", nullable = false) private Integer progress;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getOwnerEmpId() { return ownerEmpId; } public void setOwnerEmpId(Integer v) { ownerEmpId = v; }
    public String getTitle() { return title; } public void setTitle(String v) { title = v; }
    public String getDescription() { return description; } public void setDescription(String v) { description = v; }
    public String getPeriodLabel() { return periodLabel; } public void setPeriodLabel(String v) { periodLabel = v; }
    public LocalDate getDueDate() { return dueDate; } public void setDueDate(LocalDate v) { dueDate = v; }
    public Long getParentGoalId() { return parentGoalId; } public void setParentGoalId(Long v) { parentGoalId = v; }
    public String getVisibility() { return visibility; } public void setVisibility(String v) { visibility = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getProgress() { return progress; } public void setProgress(Integer v) { progress = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
