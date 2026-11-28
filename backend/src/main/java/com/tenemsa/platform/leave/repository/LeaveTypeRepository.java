package com.tenemsa.platform.leave.repository;

import com.tenemsa.platform.leave.model.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Long> {
    List<LeaveType> findByCompanyIdOrderBySortOrderAscIdAsc(Long companyId);
    Optional<LeaveType> findByIdAndCompanyId(Long id, Long companyId);
    boolean existsByCompanyIdAndNameIgnoreCase(Long companyId, String name);
    long countByCompanyId(Long companyId);
}
