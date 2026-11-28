package com.tenemsa.platform.feedback.repository;

import com.tenemsa.platform.feedback.model.ProductFeedback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Queries for feedback about the product itself.
 * The search query uses an empty string or 0 to mean any, so no parameter is ever null; null parameters behave differently across databases.
 */
public interface ProductFeedbackRepository extends JpaRepository<ProductFeedback, Long> {

    long countByCompanyIdAndSubmitterEmpIdAndCreatedAtAfter(Long companyId, Integer empId, LocalDateTime after);

    List<ProductFeedback> findTop50ByCompanyIdAndSubmitterEmpIdOrderByCreatedAtDesc(Long companyId, Integer empId);

    /** Empty string / 0 mean "any", so no parameter is ever null (null parameters are unreliable across databases). */
    @Query("select f from ProductFeedback f where (:status = '' or f.status = :status) and (:category = '' or f.category = :category) "
            + "and (:area = '' or f.area = :area) and (:rating = 0 or f.rating = :rating) "
            + "and (:q = '%' or lower(f.message) like :q or lower(f.companyName) like :q or lower(f.submitterName) like :q) "
            + "order by f.createdAt desc")
    Page<ProductFeedback> search(@Param("status") String status, @Param("category") String category, @Param("area") String area,
                                 @Param("rating") int rating, @Param("q") String q, Pageable pageable);
}
