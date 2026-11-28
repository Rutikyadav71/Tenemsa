package com.tenemsa.platform.payroll.repository;

import com.tenemsa.platform.payroll.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {
    Optional<PayrollRun> findByIdAndCompanyId(Long id, Long companyId);
    List<PayrollRun> findByCompanyIdOrderByPeriodYmDesc(Long companyId);
    boolean existsByCompanyIdAndPeriodYm(Long companyId, String periodYm);
}
