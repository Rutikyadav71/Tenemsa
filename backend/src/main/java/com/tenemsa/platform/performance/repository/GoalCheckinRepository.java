package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GoalCheckinRepository extends JpaRepository<GoalCheckin, Long> {
    List<GoalCheckin> findTop30ByCompanyIdAndGoalIdOrderByIdDesc(Long companyId, Long goalId);
    void deleteByGoalId(Long goalId);
}
