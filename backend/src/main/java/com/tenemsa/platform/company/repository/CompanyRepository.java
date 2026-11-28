package com.tenemsa.platform.company.repository;

import com.tenemsa.platform.company.model.Company;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /** Active, publicly listed workspaces whose name or address contains the text. {@code q} must be lower case with no wildcards. */
    @Query("SELECT c FROM Company c WHERE c.status = 'ACTIVE' AND c.listedPublicly = true "
         + "AND (LOWER(c.name) LIKE CONCAT('%', :q, '%') OR LOWER(c.slug) LIKE CONCAT('%', :q, '%')) ORDER BY c.name")
    List<Company> searchListed(@Param("q") String q, Pageable page);
}
