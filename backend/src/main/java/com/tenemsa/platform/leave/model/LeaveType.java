package com.tenemsa.platform.leave.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A kind of leave a company offers (annual, sick, casual, unpaid...) with its yearly allowance. */
@Entity
@Table(name = "leave_types")
public class LeaveType {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(nullable = false, length = 40) private String name;
    @Column(name = "days_per_year", nullable = false) private double daysPerYear;
    @Column(name = "carry_forward_max", nullable = false) private double carryForwardMax;
    /** When true there is no yearly cap (for example unpaid leave). */
    @Column(nullable = false) private boolean unlimited;
    @Column(nullable = false) private boolean paid = true;
    @Column(nullable = false) private boolean active = true;
    @Column(length = 7) private String color;
    @Column(name = "sort_order", nullable = false) private int sortOrder;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public double getDaysPerYear() { return daysPerYear; } public void setDaysPerYear(double v) { daysPerYear = v; }
    public double getCarryForwardMax() { return carryForwardMax; } public void setCarryForwardMax(double v) { carryForwardMax = v; }
    public boolean isUnlimited() { return unlimited; } public void setUnlimited(boolean v) { unlimited = v; }
    public boolean isPaid() { return paid; } public void setPaid(boolean v) { paid = v; }
    public boolean isActive() { return active; } public void setActive(boolean v) { active = v; }
    public String getColor() { return color; } public void setColor(String v) { color = v; }
    public int getSortOrder() { return sortOrder; } public void setSortOrder(int v) { sortOrder = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
