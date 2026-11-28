package com.tenemsa.platform.recruitment.careers;

import com.tenemsa.platform.recruitment.model.JobOpening;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/** Read-only queries for the global jobs board: Open jobs of active companies that chose to be listed. */
public interface JobBoardRepository extends JpaRepository<JobOpening, Long> {

    String BASE = " from JobOpening o, Company c where o.companyId = c.id and o.status = 'OPEN' and c.status = 'ACTIVE' and c.jobsListed = true ";
    String FILTERS = " and (:q = '' or lower(o.title) like concat('%', :q, '%') escape '!' or lower(o.description) like concat('%', :q, '%') escape '!'"
            + " or lower(c.name) like concat('%', :q, '%') escape '!' or lower(coalesce(o.department, '')) like concat('%', :q, '%') escape '!')"
            + " and (:location = '' or lower(coalesce(o.location, '')) like concat('%', :location, '%') escape '!')"
            + " and (:type = '' or o.employmentType = :type)"
            + " and (:workMode = '' or o.workMode = :workMode)"
            + " and (:department = '' or lower(coalesce(o.department, '')) = :department)"
            + " and (:company = '' or c.slug = :company)"
            + " and o.createdAt >= :since ";
    /** A title match counts most, then the company name, then the department, then the description. With no keywords every job scores the same, so newest first. */
    String RELEVANCE = " order by (case when lower(o.title) like concat('%', :q, '%') escape '!' then 6 else 0 end"
            + " + case when lower(c.name) like concat('%', :q, '%') escape '!' then 3 else 0 end"
            + " + case when lower(coalesce(o.department, '')) like concat('%', :q, '%') escape '!' then 2 else 0 end"
            + " + case when lower(o.description) like concat('%', :q, '%') escape '!' then 1 else 0 end) desc, o.id desc";

    @Query(value = "select o, c" + BASE + FILTERS + " order by o.id desc", countQuery = "select count(o)" + BASE + FILTERS)
    Page<Object[]> searchNewest(@Param("q") String q, @Param("location") String location, @Param("type") String type, @Param("workMode") String workMode,
                                @Param("department") String department, @Param("company") String company, @Param("since") LocalDateTime since, Pageable page);

    @Query(value = "select o, c" + BASE + FILTERS + RELEVANCE, countQuery = "select count(o)" + BASE + FILTERS)
    Page<Object[]> searchRelevant(@Param("q") String q, @Param("location") String location, @Param("type") String type, @Param("workMode") String workMode,
                                  @Param("department") String department, @Param("company") String company, @Param("since") LocalDateTime since, Pageable page);

    @Query("select o, c" + BASE + " and o.id = :id")
    List<Object[]> one(@Param("id") Long id);

    @Query("select o, c" + BASE + " and o.id in :ids order by o.id desc")
    List<Object[]> byIds(@Param("ids") Collection<Long> ids);

    @Query("select distinct o.location" + BASE + " and o.location is not null and o.location <> '' order by o.location")
    List<String> locations(Pageable page);

    @Query("select distinct o.department" + BASE + " and o.department is not null and o.department <> '' order by o.department")
    List<String> departments(Pageable page);

    @Query("select c.slug, c.name, count(o)" + BASE + " group by c.slug, c.name order by count(o) desc, c.name")
    List<Object[]> companies(Pageable page);

    @Query("select o.employmentType, count(o)" + BASE + " group by o.employmentType")
    List<Object[]> types();

    @Query("select o.workMode, count(o)" + BASE + " group by o.workMode")
    List<Object[]> workModes();

    // ---- company directory ----
    String DIR = " from JobOpening o, Company c where o.companyId = c.id and o.status = 'OPEN' and c.status = 'ACTIVE' and c.jobsListed = true"
            + " and (:q = '' or lower(c.name) like concat('%', :q, '%') escape '!' or lower(coalesce(c.industry, '')) like concat('%', :q, '%') escape '!'"
            + " or lower(coalesce(c.city, '')) like concat('%', :q, '%') escape '!') ";

    @Query(value = "select c.id, count(o)" + DIR + " group by c.id, c.name order by count(o) desc, c.name", countQuery = "select count(distinct c.id)" + DIR)
    Page<Object[]> directory(@Param("q") String q, Pageable page);

    // ---- sitemap ----
    @Query("select o.id, c.slug, o.createdAt" + BASE + " order by o.id desc")
    List<Object[]> sitemapJobs(Pageable page);

    @Query("select distinct c.slug" + BASE + " order by c.slug")
    List<String> sitemapCompanies(Pageable page);
}
