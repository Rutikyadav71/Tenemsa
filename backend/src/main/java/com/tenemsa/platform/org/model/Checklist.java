package com.tenemsa.platform.org.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** A checklist started for one person (a joiner or a leaver). */
@Entity
@Table(name = "checklists")
public class Checklist {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(nullable = false, length = 12) private String kind;
    @Column(name = "start_date", nullable = false) private LocalDate startDate;
    @Column(name = "created_by", length = 255) private String createdBy;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getUserId() { return userId; } public void setUserId(Long v) { userId = v; }
    public String getKind() { return kind; } public void setKind(String v) { kind = v; }
    public LocalDate getStartDate() { return startDate; } public void setStartDate(LocalDate v) { startDate = v; }
    public String getCreatedBy() { return createdBy; } public void setCreatedBy(String v) { createdBy = v; }
}
