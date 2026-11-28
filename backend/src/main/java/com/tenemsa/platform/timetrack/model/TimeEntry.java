package com.tenemsa.platform.timetrack.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Time one person spent on a task (or a whole project) on one day. */
@Entity
@Table(name = "time_entries")
public class TimeEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "issue_id") private Long issueId;
    @Column(name = "project_id", nullable = false) private Long projectId;
    @Column(name = "work_date", nullable = false) private LocalDate workDate;
    @Column(nullable = false) private int minutes;
    @Column(length = 200) private String note;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public Long getIssueId() { return issueId; } public void setIssueId(Long v) { issueId = v; }
    public Long getProjectId() { return projectId; } public void setProjectId(Long v) { projectId = v; }
    public LocalDate getWorkDate() { return workDate; } public void setWorkDate(LocalDate v) { workDate = v; }
    public int getMinutes() { return minutes; } public void setMinutes(int v) { minutes = v; }
    public String getNote() { return note; } public void setNote(String v) { note = v; }
}
