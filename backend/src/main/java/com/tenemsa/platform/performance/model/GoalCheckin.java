package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A progress update on a goal: status, progress value and an optional note, with the author.
 * Scoped by company_id and linked to its goal by goal_id.
 */
@Entity
@Table(name = "goal_checkins")
public class GoalCheckin {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "goal_id", nullable = false) private Long goalId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "author_emp_id", nullable = false) private Integer authorEmpId;
    @Column(name = "status", nullable = false, length = 12) private String status;
    @Column(name = "progress", nullable = false) private Integer progress;
    @Column(name = "note", length = 500) private String note;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getGoalId() { return goalId; } public void setGoalId(Long v) { goalId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getAuthorEmpId() { return authorEmpId; } public void setAuthorEmpId(Integer v) { authorEmpId = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getProgress() { return progress; } public void setProgress(Integer v) { progress = v; }
    public String getNote() { return note; } public void setNote(String v) { note = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
