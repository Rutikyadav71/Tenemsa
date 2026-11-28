package com.tenemsa.platform.feedback.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** One piece of feedback from a person to the Tenemsa team: a rating, what to improve and what they wish existed. */
@Entity
@Table(name = "product_feedback")
public class ProductFeedback {
    public static final java.util.Set<String> CATEGORIES = java.util.Set.of("IDEA", "PROBLEM", "PRAISE", "QUESTION");
    public static final java.util.Set<String> AREAS = java.util.Set.of("GENERAL", "DASHBOARD", "PEOPLE", "ATTENDANCE", "LEAVE", "PROJECTS",
            "CHAT", "DOCUMENTS", "AI", "BILLING", "SETTINGS", "OTHER");
    public static final java.util.Set<String> STATUSES = java.util.Set.of("NEW", "READ", "PLANNED", "DONE", "DECLINED");

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "company_name", nullable = false, length = 150) private String companyName;
    @Column(name = "submitter_emp_id", nullable = false) private Integer submitterEmpId;
    @Column(name = "submitter_name", nullable = false, length = 150) private String submitterName;
    @Column(name = "submitter_role", length = 30) private String submitterRole;
    @Column(nullable = false) private int rating;
    @Column(nullable = false, length = 12) private String category;
    @Column(nullable = false, length = 16) private String area;
    @Column(nullable = false, columnDefinition = "TEXT") private String message;
    @Column(name = "wanted_features", columnDefinition = "TEXT") private String wantedFeatures;
    @Column(name = "page_path", length = 200) private String pagePath;
    @Column(nullable = false, length = 10) private String status = "NEW";
    @Column(name = "admin_note", columnDefinition = "TEXT") private String adminNote;
    @Column(name = "public_reply", columnDefinition = "TEXT") private String publicReply;
    @Column(name = "handled_by", length = 255) private String handledBy;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getCompanyName() { return companyName; } public void setCompanyName(String v) { companyName = v; }
    public Integer getSubmitterEmpId() { return submitterEmpId; } public void setSubmitterEmpId(Integer v) { submitterEmpId = v; }
    public String getSubmitterName() { return submitterName; } public void setSubmitterName(String v) { submitterName = v; }
    public String getSubmitterRole() { return submitterRole; } public void setSubmitterRole(String v) { submitterRole = v; }
    public int getRating() { return rating; } public void setRating(int v) { rating = v; }
    public String getCategory() { return category; } public void setCategory(String v) { category = v; }
    public String getArea() { return area; } public void setArea(String v) { area = v; }
    public String getMessage() { return message; } public void setMessage(String v) { message = v; }
    public String getWantedFeatures() { return wantedFeatures; } public void setWantedFeatures(String v) { wantedFeatures = v; }
    public String getPagePath() { return pagePath; } public void setPagePath(String v) { pagePath = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public String getAdminNote() { return adminNote; } public void setAdminNote(String v) { adminNote = v; }
    public String getPublicReply() { return publicReply; } public void setPublicReply(String v) { publicReply = v; }
    public String getHandledBy() { return handledBy; } public void setHandledBy(String v) { handledBy = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
