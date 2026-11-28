package com.tenemsa.platform.helpdesk.repository;

import com.tenemsa.platform.helpdesk.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    Optional<Ticket> findByIdAndCompanyId(Long id, Long companyId);
    List<Ticket> findByCompanyIdOrderByIdDesc(Long companyId);
    List<Ticket> findByCompanyIdAndRequesterEmpIdOrderByIdDesc(Long companyId, Integer requesterEmpId);
    long countByCompanyIdAndRequesterEmpIdAndCreatedAtAfter(Long companyId, Integer requesterEmpId, java.time.LocalDateTime after);
}
