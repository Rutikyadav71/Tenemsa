package com.tenemsa.platform.leave.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** A company holiday. It is not counted as a leave day. */
@Entity
@Table(name = "holidays")
public class Holiday {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "holiday_date", nullable = false) private LocalDate date;
    @Column(nullable = false, length = 80) private String name;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public LocalDate getDate() { return date; } public void setDate(LocalDate v) { date = v; }
    public String getName() { return name; } public void setName(String v) { name = v; }
}
