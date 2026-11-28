package com.tenemsa.platform.profile.repository;

import com.tenemsa.platform.profile.model.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    /** Always filtered by company, so one company can never read another's profiles. */
    Optional<UserProfile> findByUserIdAndCompanyId(Long userId, Long companyId);
    List<UserProfile> findAllByCompanyIdAndUserIdIn(Long companyId, Collection<Long> userIds);
    List<UserProfile> findAllByCompanyId(Long companyId);
}
