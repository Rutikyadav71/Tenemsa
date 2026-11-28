package com.tenemsa.platform.payroll.repository;

import com.tenemsa.platform.payroll.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PayslipRepository extends JpaRepository<Payslip, Long> {
    Optional<Payslip> findByIdAndCompanyId(Long id, Long companyId);
    List<Payslip> findByCompanyIdAndRunIdOrderByEmpNameAsc(Long companyId, Long runId);
    List<Payslip> findByCompanyIdAndEmpIdOrderByIdDesc(Long companyId, Integer empId);
    void deleteByCompanyIdAndRunId(Long companyId, Long runId);
}
