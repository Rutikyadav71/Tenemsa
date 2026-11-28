package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One employee's review inside a review cycle, holding the self rating and text and the manager rating and text with a submitted flag for each.
 * Once shared is true the review can no longer be changed; scope by company_id.
 */
@Entity
@Table(name = "reviews")
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "cycle_id", nullable = false) private Long cycleId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "manager_emp_id") private Integer managerEmpId;
    @Column(name = "self_rating") private Integer selfRating;
    @Column(name = "self_text", length = 2000) private String selfText;
    @Column(name = "self_submitted", nullable = false) private boolean selfSubmitted;
    @Column(name = "manager_rating") private Integer managerRating;
    @Column(name = "manager_text", length = 2000) private String managerText;
    @Column(name = "manager_submitted", nullable = false) private boolean managerSubmitted;
    @Column(name = "shared", nullable = false) private boolean shared;
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getCycleId() { return cycleId; } public void setCycleId(Long v) { cycleId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public Integer getManagerEmpId() { return managerEmpId; } public void setManagerEmpId(Integer v) { managerEmpId = v; }
    public Integer getSelfRating() { return selfRating; } public void setSelfRating(Integer v) { selfRating = v; }
    public String getSelfText() { return selfText; } public void setSelfText(String v) { selfText = v; }
    public boolean isSelfSubmitted() { return selfSubmitted; } public void setSelfSubmitted(boolean v) { selfSubmitted = v; }
    public Integer getManagerRating() { return managerRating; } public void setManagerRating(Integer v) { managerRating = v; }
    public String getManagerText() { return managerText; } public void setManagerText(String v) { managerText = v; }
    public boolean isManagerSubmitted() { return managerSubmitted; } public void setManagerSubmitted(boolean v) { managerSubmitted = v; }
    public boolean isShared() { return shared; } public void setShared(boolean v) { shared = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
