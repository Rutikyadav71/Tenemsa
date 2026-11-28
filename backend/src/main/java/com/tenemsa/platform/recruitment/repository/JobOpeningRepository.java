package com.tenemsa.platform.recruitment.repository;

import com.tenemsa.platform.recruitment.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobOpeningRepository extends JpaRepository<JobOpening, Long> {
    Optional<JobOpening> findByIdAndCompanyId(Long id, Long companyId);
    List<JobOpening> findByCompanyIdOrderByIdDesc(Long companyId);
}
