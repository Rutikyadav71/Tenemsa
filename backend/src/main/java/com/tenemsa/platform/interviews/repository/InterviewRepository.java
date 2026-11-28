package com.tenemsa.platform.interviews.repository;

import com.tenemsa.platform.interviews.model.Interview;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewRepository extends JpaRepository<Interview, Long> {
    Optional<Interview> findByIdAndCompanyId(Long id, Long companyId);
    List<Interview> findByCompanyIdOrderByStartsAtDesc(Long companyId);
    List<Interview> findByCompanyIdAndCandidateIdOrderByStartsAtAsc(Long companyId, Long candidateId);
    List<Interview> findByCompanyIdAndIdInOrderByStartsAtDesc(Long companyId, Collection<Long> ids);
    List<Interview> findByCompanyIdAndOpeningId(Long companyId, Long openingId);
    List<Interview> findByCompanyIdAndStatus(Long companyId, String status);
}
