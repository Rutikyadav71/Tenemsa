package com.tenemsa.platform.recruitment.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * An applicant for a job opening, scoped by company_id.
 * Moves through the pipeline stages (APPLIED, SCREEN, INTERVIEW, OFFER, HIRED, REJECTED) and keeps a reject reason when rejected.
 */
@Entity
@Table(name = "candidates")
public class Candidate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "opening_id", nullable = false) private Long openingId;
    @Column(name = "full_name", nullable = false, length = 120) private String fullName;
    @Column(name = "email", nullable = false, length = 160) private String email;
    @Column(name = "phone", length = 30) private String phone;
    @Column(name = "origin", nullable = false, length = 30) private String origin;
    @Column(name = "stage", nullable = false, length = 12) private String stage;
    @Column(name = "reject_reason", length = 200) private String rejectReason;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getOpeningId() { return openingId; } public void setOpeningId(Long v) { openingId = v; }
    public String getFullName() { return fullName; } public void setFullName(String v) { fullName = v; }
    public String getEmail() { return email; } public void setEmail(String v) { email = v; }
    public String getPhone() { return phone; } public void setPhone(String v) { phone = v; }
    public String getOrigin() { return origin; } public void setOrigin(String v) { origin = v; }
    public String getStage() { return stage; } public void setStage(String v) { stage = v; }
    public String getRejectReason() { return rejectReason; } public void setRejectReason(String v) { rejectReason = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
