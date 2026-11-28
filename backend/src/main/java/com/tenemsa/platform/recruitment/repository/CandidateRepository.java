package com.tenemsa.platform.recruitment.repository;

import com.tenemsa.platform.recruitment.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CandidateRepository extends JpaRepository<Candidate, Long> {
    Optional<Candidate> findByIdAndCompanyId(Long id, Long companyId);
    List<Candidate> findByCompanyIdAndOpeningIdOrderByIdDesc(Long companyId, Long openingId);
    List<Candidate> findByCompanyId(Long companyId);
    boolean existsByOpeningIdAndEmailIgnoreCase(Long openingId, String email);
    void deleteByCompanyIdAndOpeningId(Long companyId, Long openingId);
}
