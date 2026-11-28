package com.tenemsa.platform.recruitment.careers;

import com.tenemsa.platform.common.ResourceNotFoundException;
import com.tenemsa.platform.company.model.Company;
import com.tenemsa.platform.company.repository.CompanyRepository;
import com.tenemsa.platform.recruitment.model.JobOpening;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/** The global Tenemsa Jobs board: every Open job of every active company that chose to be listed, searchable by anyone. */
@Service
public class JobBoardService {

    private static final Set<String> TYPES = Set.of("FULL_TIME", "PART_TIME", "CONTRACT", "INTERN");
    private static final Set<String> MODES = Set.of("ONSITE", "HYBRID", "REMOTE");
    private final JobBoardRepository repo; private final CompanyRepository companies;

    public JobBoardService(JobBoardRepository repo, CompanyRepository companies) { this.repo = repo; this.companies = companies; }

    /** Lower-cased, trimmed, and with LIKE wildcards neutralised (the query uses ! as its escape character). */
    static String clean(String s, int max) {
        if (s == null) return "";
        String t = s.strip().toLowerCase(Locale.ROOT);
        if (t.length() > max) t = t.substring(0, max);
        return t.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    public Map<String, Object> search(String q, String location, String type, String workMode, String department, String company, String posted, String sort, int page, int size) {
        String t = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!t.isEmpty() && !TYPES.contains(t)) t = "";
        LocalDateTime since = switch (posted == null ? "" : posted) {
            case "1" -> LocalDateTime.now().minusDays(1);
            case "7" -> LocalDateTime.now().minusDays(7);
            case "30" -> LocalDateTime.now().minusDays(30);
            default -> LocalDateTime.of(2000, 1, 1, 0, 0);   // no limit; a real value avoids a null parameter in the query
        };
        int p = Math.max(0, Math.min(page, 500)), sz = Math.max(1, Math.min(size, 50));
        String dept = department == null ? "" : department.strip().toLowerCase(Locale.ROOT);
        String slug = company == null ? "" : company.strip().toLowerCase(Locale.ROOT);
        String wm = workMode == null ? "" : workMode.trim().toUpperCase(Locale.ROOT);
        if (!MODES.contains(wm)) wm = "";
        boolean newest = "new".equalsIgnoreCase(sort);     // relevance is the default; with no keywords it is the same as newest
        Page<Object[]> res = newest ? repo.searchNewest(clean(q, 80), clean(location, 80), t, wm, dept, slug, since, PageRequest.of(p, sz))
                : repo.searchRelevant(clean(q, 80), clean(location, 80), t, wm, dept, slug, since, PageRequest.of(p, sz));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object[] row : res.getContent()) items.add(card((JobOpening) row[0], (Company) row[1], 240));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items); out.put("total", res.getTotalElements()); out.put("page", p); out.put("pages", res.getTotalPages()); out.put("size", sz);
        return out;
    }

    /** Values for the filter boxes, built from what is actually on the board. */
    public Map<String, Object> facets() {
        Map<String, Long> types = new LinkedHashMap<>();
        for (Object[] r : repo.types()) types.put((String) r[0], ((Number) r[1]).longValue());
        List<Map<String, Object>> companies = new ArrayList<>();
        for (Object[] r : repo.companies(PageRequest.of(0, 40))) companies.add(Map.of("slug", r[0], "name", r[1], "jobs", ((Number) r[2]).longValue()));
        Map<String, Long> modes = new LinkedHashMap<>();
        for (Object[] r : repo.workModes()) modes.put((String) r[0], ((Number) r[1]).longValue());
        return Map.of("types", types, "workModes", modes, "locations", repo.locations(PageRequest.of(0, 40)), "departments", repo.departments(PageRequest.of(0, 40)), "companies", companies);
    }

    public Map<String, Object> detail(Long id) {
        List<Object[]> rows = id == null ? List.of() : repo.one(id);
        if (rows.isEmpty()) throw new ResourceNotFoundException("This job is no longer available.");
        Map<String, Object> m = card((JobOpening) rows.get(0)[0], (Company) rows.get(0)[1], 4000);
        m.put("description", ((JobOpening) rows.get(0)[0]).getDescription());
        return m;
    }

    private Map<String, Object> card(JobOpening o, Company c, int snippet) {
        String d = o.getDescription() == null ? "" : o.getDescription().replaceAll("\\s+", " ").strip();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId()); m.put("title", o.getTitle()); m.put("department", o.getDepartment()); m.put("location", o.getLocation());
        m.put("employmentType", o.getEmploymentType()); m.put("snippet", d.length() > snippet ? d.substring(0, snippet).stripTrailing() + "…" : d);
        m.put("postedAt", o.getCreatedAt());
        m.put("workMode", o.getWorkMode()); m.put("salaryMin", o.getSalaryMin()); m.put("salaryMax", o.getSalaryMax()); m.put("salaryCurrency", o.getSalaryCurrency()); m.put("salaryPeriod", o.getSalaryPeriod());
        Map<String, Object> co = new LinkedHashMap<>();
        co.put("name", c.getName()); co.put("slug", c.getSlug()); co.put("logoUrl", c.getLogoUrl() == null ? "" : c.getLogoUrl()); co.put("brandColor", c.getBrandColor());
        co.put("tagline", c.getTagline()); co.put("industry", c.getIndustry()); co.put("size", c.getCompanySize()); co.put("city", c.getCity()); co.put("website", c.getWebsite());
        m.put("company", co);
        return m;
    }

    /** Saved jobs: the ones still on the board, newest first. */
    public List<Map<String, Object>> batch(Collection<Long> ids) {
        List<Long> use = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().limit(30).toList();
        if (use.isEmpty()) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object[] r : repo.byIds(use)) out.add(card((JobOpening) r[0], (Company) r[1], 240));
        return out;
    }

    /** Companies that currently have open, listed jobs. */
    public Map<String, Object> directory(String q, int page, int size) {
        int p = Math.max(0, Math.min(page, 200)), sz = Math.max(1, Math.min(size, 48));
        Page<Object[]> res = repo.directory(clean(q, 80), PageRequest.of(p, sz));
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Object[] r : res.getContent()) counts.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        Map<Long, Company> byId = new HashMap<>();
        for (Company c : companies.findAllById(counts.keySet())) byId.put(c.getId(), c);
        List<Map<String, Object>> items = new ArrayList<>();
        for (var e : counts.entrySet()) {
            Company c = byId.get(e.getKey());
            if (c == null) continue;
            Map<String, Object> m = new LinkedHashMap<>(PublicCareersService.companyCard(c));
            m.put("openJobs", e.getValue());
            items.add(m);
        }
        return Map.of("items", items, "total", res.getTotalElements(), "page", p, "pages", res.getTotalPages(), "size", sz);
    }

    /** Jobs matching a saved search that were posted after {@code since}, newest first (used by job alerts). */
    public List<Map<String, Object>> newSince(String q, String location, String type, String workMode, String department, String company, java.time.LocalDateTime since, int limit) {
        Page<Object[]> res = repo.searchNewest(clean(q, 80), clean(location, 80), type == null ? "" : type, workMode == null ? "" : workMode,
                department == null ? "" : department.toLowerCase(Locale.ROOT), company == null ? "" : company.toLowerCase(Locale.ROOT), since, PageRequest.of(0, limit));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object[] r : res.getContent()) out.add(card((JobOpening) r[0], (Company) r[1], 160));
        return out;
    }
}
