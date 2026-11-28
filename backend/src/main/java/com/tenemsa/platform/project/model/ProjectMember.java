package com.tenemsa.platform.project.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A person's role in one project: LEAD (manages members, edits anything), MEMBER (works on issues) or VIEWER (read only). */
@Entity
@Table(name = "project_members", uniqueConstraints = @UniqueConstraint(name = "uq_project_member", columnNames = {"project_id", "emp_id"}))
public class ProjectMember {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "project_id", nullable = false) private Long projectId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "role", nullable = false, length = 8) private String role;
    @Column(name = "added_by_emp_id") private Integer addedByEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getProjectId() { return projectId; } public void setProjectId(Long v) { projectId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public String getRole() { return role; } public void setRole(String v) { role = v; }
    public Integer getAddedByEmpId() { return addedByEmpId; } public void setAddedByEmpId(Integer v) { addedByEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
