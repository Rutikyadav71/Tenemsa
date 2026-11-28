package com.tenemsa.platform.helpdesk.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * An audit entry for an asset: what happened, which employee it concerned and who did it.
 * Scoped by company_id and linked to its asset by asset_id.
 */
@Entity
@Table(name = "asset_history")
public class AssetHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "action", nullable = false, length = 12) private String action;
    @Column(name = "emp_id") private Integer empId;
    @Column(name = "by_emp_id", nullable = false) private Integer byEmpId;
    @Column(name = "note", length = 200) private String note;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getAssetId() { return assetId; } public void setAssetId(Long v) { assetId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getAction() { return action; } public void setAction(String v) { action = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public Integer getByEmpId() { return byEmpId; } public void setByEmpId(Integer v) { byEmpId = v; }
    public String getNote() { return note; } public void setNote(String v) { note = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
