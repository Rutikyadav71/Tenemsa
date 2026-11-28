package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A one-on-one meeting between a manager and a direct report on a given date, with shared notes.
 * Agenda and action items are stored separately in OneOnOneItem; scope by company_id.
 */
@Entity
@Table(name = "one_on_ones")
public class OneOnOne {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "manager_emp_id", nullable = false) private Integer managerEmpId;
    @Column(name = "report_emp_id", nullable = false) private Integer reportEmpId;
    @Column(name = "meeting_date", nullable = false) private LocalDate meetingDate;
    @Column(name = "notes", length = 2000) private String notes;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getManagerEmpId() { return managerEmpId; } public void setManagerEmpId(Integer v) { managerEmpId = v; }
    public Integer getReportEmpId() { return reportEmpId; } public void setReportEmpId(Integer v) { reportEmpId = v; }
    public LocalDate getMeetingDate() { return meetingDate; } public void setMeetingDate(LocalDate v) { meetingDate = v; }
    public String getNotes() { return notes; } public void setNotes(String v) { notes = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
