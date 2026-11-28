package com.tenemsa.platform.interviews.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "interview_panel")
public class InterviewPanelMember {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "interview_id", nullable = false) private Long interviewId;
    @Column(name = "emp_id", nullable = false) private Integer empId;

    public Long getId() { return id; }
    public Long getInterviewId() { return interviewId; } public void setInterviewId(Long v) { interviewId = v; }
    public Integer getEmpId() { return empId; } public void setEmpId(Integer v) { empId = v; }
}
