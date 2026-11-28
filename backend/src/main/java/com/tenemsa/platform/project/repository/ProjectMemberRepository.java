package com.tenemsa.platform.project.repository;

import com.tenemsa.platform.project.model.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {
    List<ProjectMember> findByCompanyIdAndProjectIdOrderByIdAsc(Long companyId, Long projectId);
    List<ProjectMember> findByCompanyIdAndEmpId(Long companyId, Integer empId);
    Optional<ProjectMember> findByCompanyIdAndProjectIdAndEmpId(Long companyId, Long projectId, Integer empId);
    @Transactional void deleteByCompanyIdAndProjectId(Long companyId, Long projectId);
}
