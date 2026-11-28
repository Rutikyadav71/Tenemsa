package com.tenemsa.platform.agent.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** What the agent suggests doing about one record. Nothing changes until a person approves it. */
@Entity
@Table(name = "agent_proposals")
public class AgentProposal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "subject_type", nullable = false, length = 12) private String subjectType;
    @Column(name = "subject_id", nullable = false) private Long subjectId;
    /** PENDING, APPROVED, REJECTED */
    @Column(name = "status", nullable = false, length = 10) private String status;
    @Column(name = "summary", nullable = false, length = 600) private String summary;
    @Column(name = "actions_json", nullable = false, columnDefinition = "TEXT") private String actionsJson;
    @Column(name = "model", length = 80) private String model;
    @Column(name = "prompt_version", length = 40) private String promptVersion;
    @Column(name = "requested_by_emp_id", nullable = false) private Integer requestedByEmpId;
    @Column(name = "decided_by_emp_id") private Integer decidedByEmpId;
    @Column(name = "decided_at") private LocalDateTime decidedAt;
    @Column(name = "outcome", length = 600) private String outcome;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public String getSubjectType() { return subjectType; } public void setSubjectType(String v) { subjectType = v; }
    public Long getSubjectId() { return subjectId; } public void setSubjectId(Long v) { subjectId = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public String getSummary() { return summary; } public void setSummary(String v) { summary = v; }
    public String getActionsJson() { return actionsJson; } public void setActionsJson(String v) { actionsJson = v; }
    public String getModel() { return model; } public void setModel(String v) { model = v; }
    public String getPromptVersion() { return promptVersion; } public void setPromptVersion(String v) { promptVersion = v; }
    public Integer getRequestedByEmpId() { return requestedByEmpId; } public void setRequestedByEmpId(Integer v) { requestedByEmpId = v; }
    public Integer getDecidedByEmpId() { return decidedByEmpId; } public void setDecidedByEmpId(Integer v) { decidedByEmpId = v; }
    public LocalDateTime getDecidedAt() { return decidedAt; } public void setDecidedAt(LocalDateTime v) { decidedAt = v; }
    public String getOutcome() { return outcome; } public void setOutcome(String v) { outcome = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
