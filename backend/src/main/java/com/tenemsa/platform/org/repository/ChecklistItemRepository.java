package com.tenemsa.platform.org.repository;

import com.tenemsa.platform.org.model.ChecklistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChecklistItemRepository extends JpaRepository<ChecklistItem, Long> {
    List<ChecklistItem> findByCompanyIdAndChecklistIdInOrderBySortOrderAscIdAsc(Long companyId, Collection<Long> checklistIds);
    Optional<ChecklistItem> findByIdAndCompanyId(Long id, Long companyId);
}
