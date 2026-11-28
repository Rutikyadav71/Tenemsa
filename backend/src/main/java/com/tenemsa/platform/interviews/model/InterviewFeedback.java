package com.tenemsa.platform.interviews.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One interviewer's feedback on an interview: rating, recommendation, strengths, concerns and notes.
 * Linked to its interview by interview_id; scope access through the interview's company.
 */
@Entity
@Table(name = "interview_feedback")
public class InterviewFeedback {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "interview_id", nullable = false) private Long interviewId;
    @Column(name = "emp_id", nullable = false) private Integer empId;
    @Column(name = "rating", nullable = false) private Integer rating;
    @Column(name = "recommendation", nullable = false, length = 12) private String recommendation;
    @Column(name = "strengths", length = 1500) private String strengths;
    @Column(name = "concerns", length = 1500) private String concerns;
    @Column(name = "notes", length = 3000) private String notes;
    @Column(name = "submitted_at", nullable = false) private LocalDateTime submittedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getInterviewId() { return interviewId; } public void setInterviewId(Long v) { interviewId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
    public Integer getRating() { return rating; } public void setRating(Integer v) { rating = v; }
    public String getRecommendation() { return recommendation; } public void setRecommendation(String v) { recommendation = v; }
    public String getStrengths() { return strengths; } public void setStrengths(String v) { strengths = v; }
    public String getConcerns() { return concerns; } public void setConcerns(String v) { concerns = v; }
    public String getNotes() { return notes; } public void setNotes(String v) { notes = v; }
    public LocalDateTime getSubmittedAt() { return submittedAt; } public void setSubmittedAt(LocalDateTime v) { submittedAt = v; }
}
