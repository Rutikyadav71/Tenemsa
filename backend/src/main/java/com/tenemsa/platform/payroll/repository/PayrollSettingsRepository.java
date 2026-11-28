package com.tenemsa.platform.payroll.repository;

import com.tenemsa.platform.payroll.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PayrollSettingsRepository extends JpaRepository<PayrollSettings, Long> {
    Optional<PayrollSettings> findByCompanyId(Long companyId);
}
