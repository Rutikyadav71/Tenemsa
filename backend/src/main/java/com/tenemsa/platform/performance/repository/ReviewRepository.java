package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    Optional<Review> findByIdAndCompanyId(Long id, Long companyId);
    List<Review> findByCompanyIdAndCycleIdOrderByIdAsc(Long companyId, Long cycleId);
    List<Review> findByCompanyIdAndEmpIdOrderByIdDesc(Long companyId, Integer empId);
    List<Review> findByCompanyIdAndManagerEmpIdOrderByIdDesc(Long companyId, Integer managerEmpId);
    boolean existsByCycleIdAndEmpId(Long cycleId, Integer empId);
}
