package com.tenemsa.platform.helpdesk.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A helpdesk ticket raised by an employee, with category, priority, status and an optional assignee.
 * Scoped by company_id; comments live in TicketComment.
 */
@Entity
@Table(name = "tickets")
public class Ticket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "requester_emp_id", nullable = false) private Integer requesterEmpId;
    @Column(name = "category", nullable = false, length = 12) private String category;
    @Column(name = "subject", nullable = false, length = 160) private String subject;
    @Column(name = "body", nullable = false, length = 2000) private String body;
    @Column(name = "priority", nullable = false, length = 8) private String priority;
    @Column(name = "status", nullable = false, length = 12) private String status;
    @Column(name = "assignee_emp_id") private Integer assigneeEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();
    @Column(name = "resolved_at") private LocalDateTime resolvedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getRequesterEmpId() { return requesterEmpId; } public void setRequesterEmpId(Integer v) { requesterEmpId = v; }
    public String getCategory() { return category; } public void setCategory(String v) { category = v; }
    public String getSubject() { return subject; } public void setSubject(String v) { subject = v; }
    public String getBody() { return body; } public void setBody(String v) { body = v; }
    public String getPriority() { return priority; } public void setPriority(String v) { priority = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getAssigneeEmpId() { return assigneeEmpId; } public void setAssigneeEmpId(Integer v) { assigneeEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
    public LocalDateTime getResolvedAt() { return resolvedAt; } public void setResolvedAt(LocalDateTime v) { resolvedAt = v; }
}
