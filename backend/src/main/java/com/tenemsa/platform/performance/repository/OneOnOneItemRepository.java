package com.tenemsa.platform.performance.repository;

import com.tenemsa.platform.performance.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OneOnOneItemRepository extends JpaRepository<OneOnOneItem, Long> {
    Optional<OneOnOneItem> findByIdAndCompanyId(Long id, Long companyId);
    List<OneOnOneItem> findByCompanyIdAndMeetingIdInOrderByIdAsc(Long companyId, Collection<Long> meetingIds);
}
