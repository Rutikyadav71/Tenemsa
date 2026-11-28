package com.tenemsa.platform.helpdesk.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A comment on a helpdesk ticket, scoped by company_id.
 * Comments marked internalNote are for agents only and must be filtered out for the requester.
 */
@Entity
@Table(name = "ticket_comments")
public class TicketComment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "ticket_id", nullable = false) private Long ticketId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "author_emp_id", nullable = false) private Integer authorEmpId;
    @Column(name = "body", nullable = false, length = 2000) private String body;
    @Column(name = "internal_note", nullable = false) private boolean internalNote;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getTicketId() { return ticketId; } public void setTicketId(Long v) { ticketId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getAuthorEmpId() { return authorEmpId; } public void setAuthorEmpId(Integer v) { authorEmpId = v; }
    public String getBody() { return body; } public void setBody(String v) { body = v; }
    public boolean isInternalNote() { return internalNote; } public void setInternalNote(boolean v) { internalNote = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
