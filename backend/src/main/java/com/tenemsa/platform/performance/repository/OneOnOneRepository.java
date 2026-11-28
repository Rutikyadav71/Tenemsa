package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OneOnOneRepository extends JpaRepository<OneOnOne, Long> {
    Optional<OneOnOne> findByIdAndCompanyId(Long id, Long companyId);
    List<OneOnOne> findTop100ByCompanyIdAndManagerEmpIdOrCompanyIdAndReportEmpIdOrderByMeetingDateDescIdDesc(Long c1, Integer m, Long c2, Integer r);
}
