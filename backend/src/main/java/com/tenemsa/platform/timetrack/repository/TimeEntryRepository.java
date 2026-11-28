package com.tenemsa.platform.timetrack.repository;

import com.tenemsa.platform.timetrack.model.TimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TimeEntryRepository extends JpaRepository<TimeEntry, Long> {
    Optional<TimeEntry> findByIdAndCompanyId(Long id, Long companyId);
    List<TimeEntry> findByCompanyIdAndEmpIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(Long companyId, Integer empId, LocalDate from, LocalDate to);
    List<TimeEntry> findByCompanyIdAndWorkDateBetweenOrderByWorkDateAscIdAsc(Long companyId, LocalDate from, LocalDate to);
    List<TimeEntry> findByCompanyIdAndEmpIdAndWorkDate(Long companyId, Integer empId, LocalDate date);
}
