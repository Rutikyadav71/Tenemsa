package com.tenemsa.platform.org.repository;

import com.tenemsa.platform.org.model.Checklist;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ChecklistRepository extends JpaRepository<Checklist, Long> {
    Optional<Checklist> findByIdAndCompanyId(Long id, Long companyId);
    List<Checklist> findByCompanyIdOrderByIdDesc(Long companyId);
    List<Checklist> findByCompanyIdAndUserIdOrderByIdDesc(Long companyId, Long userId);
}
