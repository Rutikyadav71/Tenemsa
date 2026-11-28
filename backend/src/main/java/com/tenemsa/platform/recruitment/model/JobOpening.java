package com.tenemsa.platform.recruitment.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A job opening for a company with title, department, location, type, work mode and optional salary range.
 * Status says whether it is open or closed; candidates link to it by opening_id.
 */
@Entity
@Table(name = "job_openings")
public class JobOpening {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "title", nullable = false, length = 120) private String title;
    @Column(name = "department", length = 80) private String department;
    @Column(name = "location", length = 80) private String location;
    @Column(name = "employment_type", nullable = false, length = 20) private String employmentType;
    @Column(name = "description", nullable = false, length = 4000) private String description;
    @Column(name = "status", nullable = false, length = 10) private String status;
    @Column(name = "created_by_emp_id", nullable = false) private Integer createdByEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "closed_at") private LocalDateTime closedAt = LocalDateTime.now();
    /** ONSITE, HYBRID or REMOTE. */
    @Column(name = "work_mode", nullable = false, length = 8) private String workMode = "ONSITE";
    @Column(name = "salary_min") private Integer salaryMin;
    @Column(name = "salary_max") private Integer salaryMax;
    @Column(name = "salary_currency", length = 3) private String salaryCurrency;
    /** YEAR, MONTH or HOUR. */
    @Column(name = "salary_period", length = 5) private String salaryPeriod;

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getTitle() { return title; } public void setTitle(String v) { title = v; }
    public String getDepartment() { return department; } public void setDepartment(String v) { department = v; }
    public String getLocation() { return location; } public void setLocation(String v) { location = v; }
    public String getEmploymentType() { return employmentType; } public void setEmploymentType(String v) { employmentType = v; }
    public String getDescription() { return description; } public void setDescription(String v) { description = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getCreatedByEmpId() { return createdByEmpId; } public void setCreatedByEmpId(Integer v) { createdByEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getClosedAt() { return closedAt; } public void setClosedAt(LocalDateTime v) { closedAt = v; }
    public String getWorkMode() { return workMode; } public void setWorkMode(String v) { workMode = v; }
    public Integer getSalaryMin() { return salaryMin; } public void setSalaryMin(Integer v) { salaryMin = v; }
    public Integer getSalaryMax() { return salaryMax; } public void setSalaryMax(Integer v) { salaryMax = v; }
    public String getSalaryCurrency() { return salaryCurrency; } public void setSalaryCurrency(String v) { salaryCurrency = v; }
    public String getSalaryPeriod() { return salaryPeriod; } public void setSalaryPeriod(String v) { salaryPeriod = v; }
}
