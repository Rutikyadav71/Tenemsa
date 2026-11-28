package com.tenemsa.platform.helpdesk.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A company asset (laptop, phone and so on) with tag, category, serial number, warranty and status.
 * assignedEmpId says who holds it; changes are recorded in AssetHistory. Scoped by company_id.
 */
@Entity
@Table(name = "assets")
public class Asset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "tag", nullable = false, length = 40) private String tag;
    @Column(name = "name", nullable = false, length = 120) private String name;
    @Column(name = "category", nullable = false, length = 20) private String category;
    @Column(name = "serial_number", length = 80) private String serialNumber;
    @Column(name = "purchase_date") private LocalDate purchaseDate;
    @Column(name = "warranty_until") private LocalDate warrantyUntil;
    @Column(name = "status", nullable = false, length = 12) private String status;
    @Column(name = "assigned_emp_id") private Integer assignedEmpId;
    @Column(name = "assigned_at") private LocalDateTime assignedAt = LocalDateTime.now();
    @Column(name = "notes", length = 500) private String notes;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getTag() { return tag; } public void setTag(String v) { tag = v; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public String getCategory() { return category; } public void setCategory(String v) { category = v; }
    public String getSerialNumber() { return serialNumber; } public void setSerialNumber(String v) { serialNumber = v; }
    public LocalDate getPurchaseDate() { return purchaseDate; } public void setPurchaseDate(LocalDate v) { purchaseDate = v; }
    public LocalDate getWarrantyUntil() { return warrantyUntil; } public void setWarrantyUntil(LocalDate v) { warrantyUntil = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getAssignedEmpId() { return assignedEmpId; } public void setAssignedEmpId(Integer v) { assignedEmpId = v; }
    public LocalDateTime getAssignedAt() { return assignedAt; } public void setAssignedAt(LocalDateTime v) { assignedAt = v; }
    public String getNotes() { return notes; } public void setNotes(String v) { notes = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
