package com.tenemsa.platform.recruitment.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A note or scorecard entry on a candidate, with its kind, optional score and author.
 * Scoped by company_id and linked to its candidate by candidate_id.
 */
@Entity
@Table(name = "candidate_notes")
public class CandidateNote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "candidate_id", nullable = false) private Long candidateId;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "author_emp_id", nullable = false) private Integer authorEmpId;
    @Column(name = "kind", nullable = false, length = 10) private String kind;
    @Column(name = "score") private Integer score;
    @Column(name = "body", nullable = false, length = 1500) private String body;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCandidateId() { return candidateId; } public void setCandidateId(Long v) { candidateId = v; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Integer getAuthorEmpId() { return authorEmpId; } public void setAuthorEmpId(Integer v) { authorEmpId = v; }
    public String getKind() { return kind; } public void setKind(String v) { kind = v; }
    public Integer getScore() { return score; } public void setScore(Integer v) { score = v; }
    public String getBody() { return body; } public void setBody(String v) { body = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
