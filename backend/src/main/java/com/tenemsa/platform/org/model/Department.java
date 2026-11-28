package com.tenemsa.platform.org.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "org_departments")
public class Department {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(nullable = false, length = 80) private String name;
    @Column(name = "head_user_id") private Long headUserId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public Long getHeadUserId() { return headUserId; } public void setHeadUserId(Long v) { headUserId = v; }
}
