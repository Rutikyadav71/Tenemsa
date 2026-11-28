package com.tenemsa.platform.org.repository;

import com.tenemsa.platform.org.model.ChecklistTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ChecklistTemplateRepository extends JpaRepository<ChecklistTemplate, Long> {
    Optional<ChecklistTemplate> findByCompanyIdAndKind(Long companyId, String kind);
}
