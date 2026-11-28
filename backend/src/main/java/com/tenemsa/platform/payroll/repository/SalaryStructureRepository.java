package com.tenemsa.platform.payroll.repository;

import com.tenemsa.platform.payroll.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SalaryStructureRepository extends JpaRepository<SalaryStructure, Long> {
    Optional<SalaryStructure> findByCompanyIdAndEmpId(Long companyId, Integer empId);
    List<SalaryStructure> findByCompanyId(Long companyId);
}
