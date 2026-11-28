package com.tenemsa.platform.recruitment.repository;

import com.tenemsa.platform.recruitment.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CandidateNoteRepository extends JpaRepository<CandidateNote, Long> {
    List<CandidateNote> findByCompanyIdAndCandidateIdOrderByIdAsc(Long companyId, Long candidateId);
    void deleteByCompanyIdAndCandidateId(Long companyId, Long candidateId);
}
