package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface KeyResultRepository extends JpaRepository<KeyResult, Long> {
    Optional<KeyResult> findByIdAndCompanyId(Long id, Long companyId);
    List<KeyResult> findByCompanyIdAndGoalIdInOrderBySortOrderAscIdAsc(Long companyId, Collection<Long> goalIds);
    void deleteByGoalId(Long goalId);
}
