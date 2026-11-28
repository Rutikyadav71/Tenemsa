package com.tenemsa.platform.recruitment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The bytes of a CV (up to 5 MB). */
@Entity
@Table(name = "candidate_cv_files")
public class CandidateCvFile {
    @Id @Column(name = "cv_id") private Long cvId;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "content", nullable = false, length = 8_388_608)
    private byte[] content;

    public CandidateCvFile() {}
    public CandidateCvFile(Long cvId, byte[] content) { this.cvId = cvId; this.content = content; }
    public Long getCvId() { return cvId; }
    public byte[] getContent() { return content; }
}
