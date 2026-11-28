package com.tenemsa.platform.leave.repository;

import com.tenemsa.platform.leave.model.LeaveBalanceAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeaveBalanceAdjustmentRepository extends JpaRepository<LeaveBalanceAdjustment, Long> {
    List<LeaveBalanceAdjustment> findByCompanyIdAndEmpIdAndBalanceYearBetween(Long companyId, int empId, int from, int to);
    List<LeaveBalanceAdjustment> findTop50ByCompanyIdAndEmpIdOrderByCreatedAtDesc(Long companyId, int empId);
}
