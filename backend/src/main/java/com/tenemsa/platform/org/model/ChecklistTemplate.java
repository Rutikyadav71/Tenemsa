package com.tenemsa.platform.org.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** The standard list of steps for joiners (ONBOARDING) or leavers (OFFBOARDING). Steps are kept as JSON text. */
@Entity
@Table(name = "checklist_templates")
public class ChecklistTemplate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(nullable = false, length = 12) private String kind;
    @Column(name = "items_json", nullable = false, columnDefinition = "TEXT") private String itemsJson;
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getKind() { return kind; } public void setKind(String v) { kind = v; }
    public String getItemsJson() { return itemsJson; } public void setItemsJson(String v) { itemsJson = v; updatedAt = LocalDateTime.now(); }
}
