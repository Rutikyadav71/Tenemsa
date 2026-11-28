package com.tenemsa.platform.recruitment.careers;

import com.tenemsa.platform.common.ResourceNotFoundException;
import com.tenemsa.platform.company.model.Company;
import com.tenemsa.platform.company.repository.CompanyRepository;
import com.tenemsa.platform.company.service.CompanyAccessGuard;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.mail.EmailService;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.recruitment.model.Candidate;
import com.tenemsa.platform.recruitment.model.JobOpening;
import com.tenemsa.platform.recruitment.repository.JobOpeningRepository;
import com.tenemsa.platform.recruitment.service.CvService;
import com.tenemsa.platform.recruitment.service.RecruitmentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

/** The public side of recruitment: anyone can see a company's OPEN jobs and apply. Nothing else about the company is exposed. */
@Service
public class PublicCareersService {

    private final CompanyRepository companies; private final CompanyAccessGuard guard; private final JobOpeningRepository openings;
    private final RecruitmentService recruitment; private final CvService cvs; private final UserRepository users;
    private final NotificationService notifications; private final EmailService email;

    public PublicCareersService(CompanyRepository companies, CompanyAccessGuard guard, JobOpeningRepository openings, RecruitmentService recruitment,
                                CvService cvs, UserRepository users, NotificationService notifications, EmailService email) {
        this.companies = companies; this.guard = guard; this.openings = openings; this.recruitment = recruitment; this.cvs = cvs;
        this.users = users; this.notifications = notifications; this.email = email;
    }

    /** The public face of a company: only fields it chose to publish on its profile. Never contact details or the address. */
    static Map<String, Object> companyCard(Company c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", c.getName()); m.put("slug", c.getSlug()); m.put("logoUrl", c.getLogoUrl() == null ? "" : c.getLogoUrl()); m.put("brandColor", c.getBrandColor());
        m.put("tagline", c.getTagline()); m.put("industry", c.getIndustry()); m.put("size", c.getCompanySize()); m.put("city", c.getCity()); m.put("website", c.getWebsite());
        return m;
    }

    private Company company(String slug) {
        Company c = slug == null ? null : companies.findBySlug(slug.trim().toLowerCase(Locale.ROOT)).orElse(null);
        if (c == null || guard.isSuspended(c.getId())) throw new ResourceNotFoundException("This careers page does not exist.");
        return c;
    }

    public Map<String, Object> page(String slug) {
        Company c = company(slug);
        List<Map<String, Object>> jobs = new ArrayList<>();
        for (JobOpening o : openings.findByCompanyIdOrderByIdDesc(c.getId())) {
            if (!"OPEN".equals(o.getStatus())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId()); m.put("title", o.getTitle()); m.put("department", o.getDepartment()); m.put("location", o.getLocation());
            m.put("employmentType", o.getEmploymentType()); m.put("description", o.getDescription());
            m.put("workMode", o.getWorkMode()); m.put("salaryMin", o.getSalaryMin()); m.put("salaryMax", o.getSalaryMax()); m.put("salaryCurrency", o.getSalaryCurrency()); m.put("salaryPeriod", o.getSalaryPeriod()); m.put("postedAt", o.getCreatedAt());
            jobs.add(m);
        }
        Map<String, Object> co = new LinkedHashMap<>(companyCard(c));
        co.put("description", c.getDescription()); co.put("country", c.getCountry()); co.put("foundedYear", c.getFoundedYear()); co.put("linkedinUrl", c.getLinkedinUrl());
        co.put("openJobs", jobs.size());
        return Map.of("company", co, "openings", jobs);
    }

    @Transactional
    public void apply(String slug, Long openingId, String name, String emailAddress, String phone, String cover, String honeypot, MultipartFile cv) {
        if (honeypot != null && !honeypot.isBlank()) return;               // a bot filled the hidden field: pretend it worked
        Company c = company(slug);
        JobOpening o = openingId == null ? null : openings.findByIdAndCompanyId(openingId, c.getId()).orElse(null);
        if (o == null || !"OPEN".equals(o.getStatus())) throw new IllegalArgumentException("This job is no longer accepting applications.");
        String note = cover == null ? "" : cover.trim();
        if (note.length() > 1400) throw new IllegalArgumentException("Keep the cover note under 1400 characters.");
        CvService.Checked checked = cv == null || cv.isEmpty() ? null : cvs.check(cv);   // validate before anything is saved

        Candidate cand = recruitment.addCandidate(c.getId(), new RecruitmentService.CandidateInput(o.getId(), name, emailAddress, phone, "CAREERS"));
        if (!note.isEmpty()) recruitment.addNote(c.getId(), cand.getId(), o.getCreatedByEmpId(), "NOTE", null, "[Cover note from the applicant] " + note);
        if (checked != null) cvs.store(c.getId(), cand.getId(), checked);

        try {
            List<Integer> hr = new ArrayList<>();
            for (Role r : List.of(Role.OWNER, Role.HR)) for (User u : users.findAllByCompanyIdAndRole(c.getId(), r)) if (u.getEmpId() != null) hr.add(u.getEmpId());
            if (!hr.isEmpty()) notifications.sendInAppOnly(c.getId(), hr, "RECRUITMENT", "New application for " + o.getTitle() + " from the careers page.");
        } catch (RuntimeException ignored) { /* the application matters more than the notice */ }
        email.sendApplicationEmail(cand.getEmail(), cand.getFullName(), c.getName(), o.getTitle());
    }
}
