package com.tenemsa.platform.recruitment.careers;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** An email subscription to a saved job search. Nobody has an account: the secret token in the emailed links is the only key. */
@Entity
@Table(name = "job_alerts", uniqueConstraints = @UniqueConstraint(name = "uq_job_alert_token", columnNames = "token"))
public class JobAlert {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "email", nullable = false, length = 160) private String email;
    @Column(name = "token", nullable = false, length = 64) private String token;
    @Column(name = "confirmed", nullable = false) private boolean confirmed = false;
    @Column(name = "keywords", length = 80) private String keywords;
    @Column(name = "location", length = 80) private String location;
    @Column(name = "work_mode", length = 8) private String workMode;
    @Column(name = "job_type", length = 10) private String jobType;
    @Column(name = "department", length = 80) private String department;
    @Column(name = "company_slug", length = 80) private String companySlug;
    /** DAILY or WEEKLY */
    @Column(name = "frequency", nullable = false, length = 6) private String frequency;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "confirmed_at") private LocalDateTime confirmedAt;
    @Column(name = "last_sent_at") private LocalDateTime lastSentAt;

    public Long getId() { return id; }
    public String getEmail() { return email; } public void setEmail(String v) { email = v; }
    public String getToken() { return token; } public void setToken(String v) { token = v; }
    public boolean isConfirmed() { return confirmed; } public void setConfirmed(boolean v) { confirmed = v; }
    public String getKeywords() { return keywords; } public void setKeywords(String v) { keywords = v; }
    public String getLocation() { return location; } public void setLocation(String v) { location = v; }
    public String getWorkMode() { return workMode; } public void setWorkMode(String v) { workMode = v; }
    public String getJobType() { return jobType; } public void setJobType(String v) { jobType = v; }
    public String getDepartment() { return department; } public void setDepartment(String v) { department = v; }
    public String getCompanySlug() { return companySlug; } public void setCompanySlug(String v) { companySlug = v; }
    public String getFrequency() { return frequency; } public void setFrequency(String v) { frequency = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; } public void setConfirmedAt(LocalDateTime v) { confirmedAt = v; }
    public LocalDateTime getLastSentAt() { return lastSentAt; } public void setLastSentAt(LocalDateTime v) { lastSentAt = v; }
}
