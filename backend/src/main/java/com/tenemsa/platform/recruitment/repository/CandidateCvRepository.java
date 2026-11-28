package com.tenemsa.platform.recruitment.repository;

import com.tenemsa.platform.recruitment.model.CandidateCv;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CandidateCvRepository extends JpaRepository<CandidateCv, Long> {
    Optional<CandidateCv> findByCompanyIdAndCandidateId(Long companyId, Long candidateId);
}
