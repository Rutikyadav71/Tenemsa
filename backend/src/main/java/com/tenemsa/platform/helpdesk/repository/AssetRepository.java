package com.tenemsa.platform.helpdesk.repository;

import com.tenemsa.platform.helpdesk.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {
    Optional<Asset> findByIdAndCompanyId(Long id, Long companyId);
    List<Asset> findByCompanyIdOrderByIdDesc(Long companyId);
    List<Asset> findByCompanyIdAndAssignedEmpIdOrderByIdDesc(Long companyId, Integer assignedEmpId);
    boolean existsByCompanyIdAndTagIgnoreCase(Long companyId, String tag);
}
