package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Feedback from one colleague to another, scoped by company_id.
 * An anonymous entry still stores the sender, but the service hides the author when it is read.
 */
@Entity
@Table(name = "peer_feedback")
public class PeerFeedback {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "from_emp_id", nullable = false) private Integer fromEmpId;
    @Column(name = "to_emp_id", nullable = false) private Integer toEmpId;
    @Column(name = "kind", nullable = false, length = 12) private String kind;
    @Column(name = "message", nullable = false, length = 1000) private String message;
    @Column(name = "anonymous", nullable = false) private boolean anonymous;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getFromEmpId() { return fromEmpId; } public void setFromEmpId(Integer v) { fromEmpId = v; }
    public Integer getToEmpId() { return toEmpId; } public void setToEmpId(Integer v) { toEmpId = v; }
    public String getKind() { return kind; } public void setKind(String v) { kind = v; }
    public String getMessage() { return message; } public void setMessage(String v) { message = v; }
    public boolean isAnonymous() { return anonymous; } public void setAnonymous(boolean v) { anonymous = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
