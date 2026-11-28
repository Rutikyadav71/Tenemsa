package com.tenemsa.platform.helpdesk.repository;

import com.tenemsa.platform.helpdesk.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {
    List<TicketComment> findByCompanyIdAndTicketIdOrderByIdAsc(Long companyId, Long ticketId);
}
