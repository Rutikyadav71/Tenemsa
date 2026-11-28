package com.tenemsa.platform.agent.repository;

import com.tenemsa.platform.agent.model.AgentProposal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AgentProposalRepository extends JpaRepository<AgentProposal, Long> {
    Optional<AgentProposal> findByIdAndCompanyId(Long id, Long companyId);
    List<AgentProposal> findTop100ByCompanyIdOrderByIdDesc(Long companyId);
    List<AgentProposal> findTop100ByCompanyIdAndStatusOrderByIdDesc(Long companyId, String status);
    List<AgentProposal> findByCompanyIdAndSubjectTypeAndSubjectIdOrderByIdDesc(Long companyId, String subjectType, Long subjectId);
    boolean existsByCompanyIdAndSubjectTypeAndSubjectIdAndStatus(Long companyId, String subjectType, Long subjectId, String status);
}
