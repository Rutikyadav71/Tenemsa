package com.tenemsa.platform.org.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One task on a checklist, scoped by company_id. The owner field says who does it (EMPLOYEE, MANAGER, HR or IT),
 * and done, doneBy and doneAt record who completed it and when.
 */
@Entity
@Table(name = "checklist_items")
public class ChecklistItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "checklist_id", nullable = false) private Long checklistId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(nullable = false, length = 160) private String title;
    /** Who does it: EMPLOYEE, MANAGER, HR or IT. */
    @Column(nullable = false, length = 12) private String owner;
    @Column(name = "due_date") private LocalDate dueDate;
    @Column(nullable = false) private boolean done;
    @Column(name = "done_by", length = 150) private String doneBy;
    @Column(name = "done_at") private LocalDateTime doneAt;
    @Column(name = "sort_order", nullable = false) private int sortOrder;

    public Long getId() { return id; }
    public Long getChecklistId() { return checklistId; } public void setChecklistId(Long v) { checklistId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getTitle() { return title; } public void setTitle(String v) { title = v; }
    public String getOwner() { return owner; } public void setOwner(String v) { owner = v; }
    public LocalDate getDueDate() { return dueDate; } public void setDueDate(LocalDate v) { dueDate = v; }
    public boolean isDone() { return done; } public void setDone(boolean v) { done = v; }
    public String getDoneBy() { return doneBy; } public void setDoneBy(String v) { doneBy = v; }
    public LocalDateTime getDoneAt() { return doneAt; } public void setDoneAt(LocalDateTime v) { doneAt = v; }
    public int getSortOrder() { return sortOrder; } public void setSortOrder(int v) { sortOrder = v; }
}
