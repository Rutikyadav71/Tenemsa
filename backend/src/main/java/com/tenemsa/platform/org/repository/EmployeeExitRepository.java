package com.tenemsa.platform.org.repository;

import com.tenemsa.platform.org.model.EmployeeExit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Every finder is scoped by company_id except the daily sweep, which handles all companies. */
public interface EmployeeExitRepository extends JpaRepository<EmployeeExit, Long> {
    List<EmployeeExit> findByCompanyId(Long companyId);
    Optional<EmployeeExit> findByCompanyIdAndUserId(Long companyId, Long userId);
    List<EmployeeExit> findByStatusAndLastWorkingDayBefore(String status, LocalDate day);
}
