package com.tenemsa.platform.interviews.repository;

import com.tenemsa.platform.interviews.model.InterviewPanelMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface InterviewPanelRepository extends JpaRepository<InterviewPanelMember, Long> {
    List<InterviewPanelMember> findByInterviewId(Long interviewId);
    List<InterviewPanelMember> findByInterviewIdIn(Collection<Long> interviewIds);
    List<InterviewPanelMember> findByEmpId(Integer empId);
    void deleteByInterviewId(Long interviewId);
}
