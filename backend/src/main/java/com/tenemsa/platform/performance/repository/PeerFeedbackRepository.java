package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PeerFeedbackRepository extends JpaRepository<PeerFeedback, Long> {
    List<PeerFeedback> findTop100ByCompanyIdAndToEmpIdOrderByIdDesc(Long companyId, Integer toEmpId);
    List<PeerFeedback> findTop100ByCompanyIdAndFromEmpIdOrderByIdDesc(Long companyId, Integer fromEmpId);
    long countByCompanyIdAndFromEmpIdAndCreatedAtAfter(Long companyId, Integer fromEmpId, java.time.LocalDateTime after);
}
