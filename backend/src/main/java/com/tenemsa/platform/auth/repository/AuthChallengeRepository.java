package com.tenemsa.platform.auth.repository;

import com.tenemsa.platform.auth.model.AuthChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

public interface AuthChallengeRepository extends JpaRepository<AuthChallenge, String> {
    @Modifying
    @Transactional
    @Query("DELETE FROM AuthChallenge c WHERE c.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") LocalDateTime cutoff);

    /** How many codes were started for one address recently: the brake on mail bombing through sign-up. */
    @Query("SELECT COUNT(c) FROM AuthChallenge c WHERE c.email = :email AND c.createdAt > :since")
    long countRecentForEmail(@Param("email") String email, @Param("since") LocalDateTime since);
}
