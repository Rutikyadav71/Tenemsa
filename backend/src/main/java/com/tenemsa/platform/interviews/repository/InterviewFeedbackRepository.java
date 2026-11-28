package com.tenemsa.platform.interviews.repository;

import com.tenemsa.platform.interviews.model.InterviewFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewFeedbackRepository extends JpaRepository<InterviewFeedback, Long> {
    List<InterviewFeedback> findByInterviewId(Long interviewId);
    List<InterviewFeedback> findByInterviewIdIn(Collection<Long> interviewIds);
    Optional<InterviewFeedback> findByInterviewIdAndEmpId(Long interviewId, Integer empId);
    void deleteByInterviewId(Long interviewId);
}
