package com.tenemsa.platform.interviews.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A scheduled interview round for a candidate and opening, scoped by company_id.
 * Holds start time, duration, mode, meeting link or location, status and an external calendar id.
 */
@Entity
@Table(name = "interviews")
public class Interview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "company_id", nullable = false) private Long companyId;
    @Column(name = "candidate_id", nullable = false) private Long candidateId;
    @Column(name = "opening_id", nullable = false) private Long openingId;
    @Column(name = "round_name", nullable = false, length = 60) private String roundName;
    @Column(name = "starts_at", nullable = false) private LocalDateTime startsAt;
    @Column(name = "duration_min", nullable = false) private Integer durationMin;
    @Column(name = "meeting_mode", nullable = false, length = 12) private String meetingMode;
    @Column(name = "meeting_url", length = 500) private String meetingUrl;
    @Column(name = "external_id", length = 160) private String externalId;
    @Column(name = "location", length = 200) private String location;
    @Column(name = "notes", length = 1000) private String notes;
    @Column(name = "status", nullable = false, length = 12) private String status;
    @Column(name = "created_by_emp_id", nullable = false) private Integer createdByEmpId;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; } public void setCompanyId(Long v) { companyId = v; }
    public Long getCandidateId() { return candidateId; } public void setCandidateId(Long v) { candidateId = v; }
    public Long getOpeningId() { return openingId; } public void setOpeningId(Long v) { openingId = v; }
    public String getRoundName() { return roundName; } public void setRoundName(String v) { roundName = v; }
    public LocalDateTime getStartsAt() { return startsAt; } public void setStartsAt(LocalDateTime v) { startsAt = v; }
    public Integer getDurationMin() { return durationMin; } public void setDurationMin(Integer v) { durationMin = v; }
    public String getMeetingMode() { return meetingMode; } public void setMeetingMode(String v) { meetingMode = v; }
    public String getMeetingUrl() { return meetingUrl; } public void setMeetingUrl(String v) { meetingUrl = v; }
    public String getExternalId() { return externalId; } public void setExternalId(String v) { externalId = v; }
    public String getLocation() { return location; } public void setLocation(String v) { location = v; }
    public String getNotes() { return notes; } public void setNotes(String v) { notes = v; }
    public String getStatus() { return status; } public void setStatus(String v) { status = v; }
    public Integer getCreatedByEmpId() { return createdByEmpId; } public void setCreatedByEmpId(Integer v) { createdByEmpId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
