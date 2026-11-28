package com.tenemsa.platform.recruitment.careers;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface JobAlertRepository extends JpaRepository<JobAlert, Long> {
    Optional<JobAlert> findByToken(String token);
    long countByEmailIgnoreCase(String email);
    List<JobAlert> findByEmailIgnoreCase(String email);
    List<JobAlert> findByConfirmedTrueOrderByIdAsc();
    @Transactional long deleteByConfirmedFalseAndCreatedAtBefore(LocalDateTime before);
}
