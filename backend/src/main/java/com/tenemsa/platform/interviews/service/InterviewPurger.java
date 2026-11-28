package com.tenemsa.platform.interviews.service;

import com.tenemsa.platform.interviews.model.Interview;
import com.tenemsa.platform.interviews.repository.InterviewFeedbackRepository;
import com.tenemsa.platform.interviews.repository.InterviewPanelRepository;
import com.tenemsa.platform.interviews.repository.InterviewRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Removes interviews with their panel and scorecards when a candidate or opening is deleted. Meetings at Zoom/Google/Teams are left alone. */
@Component
public class InterviewPurger {

    private final InterviewRepository interviews; private final InterviewPanelRepository panel; private final InterviewFeedbackRepository feedback;

    public InterviewPurger(InterviewRepository interviews, InterviewPanelRepository panel, InterviewFeedbackRepository feedback) {
        this.interviews = interviews; this.panel = panel; this.feedback = feedback;
    }

    @Transactional
    public void forCandidate(Long companyId, Long candidateId) {
        for (Interview i : interviews.findByCompanyIdAndCandidateIdOrderByStartsAtAsc(companyId, candidateId)) remove(i);
    }

    @Transactional
    public void forOpening(Long companyId, Long openingId) {
        for (Interview i : interviews.findByCompanyIdAndOpeningId(companyId, openingId)) remove(i);
    }

    private void remove(Interview i) {
        feedback.deleteByInterviewId(i.getId());
        panel.deleteByInterviewId(i.getId());
        interviews.delete(i);
    }
}
