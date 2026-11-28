package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A single item (talking point or action, by kind) on a one-on-one meeting, with a done flag and who added it.
 * Scoped by company_id and linked to its meeting by meeting_id.
 */
@Entity
@Table(name = "one_on_one_items")
public class OneOnOneItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "meeting_id", nullable = false) private Long meetingId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "kind", nullable = false, length = 10) private String kind;
    @Column(name = "body", nullable = false, length = 300) private String body;
    @Column(name = "done", nullable = false) private boolean done;
    @Column(name = "added_by_emp_id", nullable = false) private Integer addedByEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getMeetingId() { return meetingId; } public void setMeetingId(Long v) { meetingId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getKind() { return kind; } public void setKind(String v) { kind = v; }
    public String getBody() { return body; } public void setBody(String v) { body = v; }
    public boolean isDone() { return done; } public void setDone(boolean v) { done = v; }
    public Integer getAddedByEmpId() { return addedByEmpId; } public void setAddedByEmpId(Integer v) { addedByEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
