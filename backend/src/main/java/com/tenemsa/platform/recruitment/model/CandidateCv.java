package com.tenemsa.platform.recruitment.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Metadata of a candidate's CV; the bytes live in candidate_cv_files so lists never load file contents. */
@Entity
@Table(name = "candidate_cvs", uniqueConstraints = @UniqueConstraint(name = "uq_candidate_cv", columnNames = "candidate_id"))
public class CandidateCv {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "candidate_id", nullable = false) private Long candidateId;
    @Column(name = "file_name", nullable = false, length = 120) private String fileName;
    @Column(name = "content_type", nullable = false, length = 120) private String contentType;
    @Column(name = "size_bytes", nullable = false) private Long sizeBytes;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getCandidateId() { return candidateId; } public void setCandidateId(Long v) { candidateId = v; }
    public String getFileName() { return fileName; } public void setFileName(String v) { fileName = v; }
    public String getContentType() { return contentType; } public void setContentType(String v) { contentType = v; }
    public Long getSizeBytes() { return sizeBytes; } public void setSizeBytes(Long v) { sizeBytes = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
