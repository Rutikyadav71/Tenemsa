package com.tenemsa.platform.performance.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A measurable result under a goal, with start, target and current values and an optional unit.
 * Scoped by company_id and linked to its goal by goal_id.
 */
@Entity
@Table(name = "key_results")
public class KeyResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "goal_id", nullable = false) private Long goalId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "title", nullable = false, length = 160) private String title;
    @Column(name = "start_value", nullable = false) private Double startValue;
    @Column(name = "target_value", nullable = false) private Double targetValue;
    @Column(name = "current_value", nullable = false) private Double currentValue;
    @Column(name = "unit", length = 20) private String unit;
    @Column(name = "sort_order", nullable = false) private Integer sortOrder;

    public Long getId() { return id; }
    public Long getGoalId() { return goalId; } public void setGoalId(Long v) { goalId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getTitle() { return title; } public void setTitle(String v) { title = v; }
    public Double getStartValue() { return startValue; } public void setStartValue(Double v) { startValue = v; }
    public Double getTargetValue() { return targetValue; } public void setTargetValue(Double v) { targetValue = v; }
    public Double getCurrentValue() { return currentValue; } public void setCurrentValue(Double v) { currentValue = v; }
    public String getUnit() { return unit; } public void setUnit(String v) { unit = v; }
    public Integer getSortOrder() { return sortOrder; } public void setSortOrder(Integer v) { sortOrder = v; }
}
