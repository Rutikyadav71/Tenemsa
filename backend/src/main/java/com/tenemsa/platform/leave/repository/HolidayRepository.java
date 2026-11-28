package com.tenemsa.platform.leave.repository;

import com.tenemsa.platform.leave.model.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    List<Holiday> findByCompanyIdAndDateBetweenOrderByDateAsc(Long companyId, LocalDate from, LocalDate to);
    Optional<Holiday> findByIdAndCompanyId(Long id, Long companyId);
    boolean existsByCompanyIdAndDate(Long companyId, LocalDate date);
}
