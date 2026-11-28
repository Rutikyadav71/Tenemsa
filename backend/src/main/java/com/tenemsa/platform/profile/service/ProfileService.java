package com.tenemsa.platform.profile.service;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.common.ResourceNotFoundException;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.profile.dto.ProfileDtos.*;
import com.tenemsa.platform.profile.model.UserProfile;
import com.tenemsa.platform.profile.repository.UserProfileRepository;
import com.tenemsa.platform.security.AuthContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.tenemsa.platform.profile.service.ProfileRules.*;

/**
 * Profiles for every person in a company.
 *
 * Who sees what: everyone in the company sees the public part (about, contact, links, work details).
 * The private part (personal contact, date of birth, gender, blood group, address, emergency contact) is for the
 * person themselves, the owner and HR. Work details (job title, employment type, joining date, who they report to)
 * can only be changed by someone allowed to update users. Every lookup is filtered by the caller's company.
 */
@Service
public class ProfileService {

    private final UserProfileRepository profiles;
    private final UserRepository users;
    private final AuthContext auth;
    private final AuditService audit;
    private final EntityManager em;

    public ProfileService(UserProfileRepository profiles, UserRepository users, AuthContext auth, AuditService audit, EntityManager em) {
        this.profiles = profiles; this.users = users; this.auth = auth; this.audit = audit; this.em = em;
    }

    // ---------- read ----------

    @Transactional(readOnly = true)
    public ProfileView me() { return view(currentUser()); }

    @Transactional(readOnly = true)
    public ProfileView get(Long userId) {
        User target = users.findByIdAndCompanyId(userId, companyId()).orElseThrow(() -> new ResourceNotFoundException("That person was not found."));
        if (target.isFrozen() && !auth.hasAuthority("user:view:any")) throw new ResourceNotFoundException("That person was not found.");
        return view(target);
    }

    private ProfileView view(User target) {
        User viewer = currentUser();
        boolean self = viewer.getId().equals(target.getId());
        Role role = auth.currentRole();
        boolean canSeePrivate = self || role == Role.OWNER || role == Role.HR;
        boolean canEditWork = auth.hasAuthority("user:update");
        UserProfile p = profiles.findByUserIdAndCompanyId(target.getId(), companyId()).orElse(null);
        UserProfile q = p != null ? p : new UserProfile(target.getId(), companyId());

        Manager manager = null;
        if (q.getReportsToUserId() != null) {
            manager = users.findByIdAndCompanyId(q.getReportsToUserId(), companyId()).map(m -> {
                String title = profiles.findByUserIdAndCompanyId(m.getId(), companyId()).map(UserProfile::getJobTitle).orElse(null);
                return new Manager(m.getId(), m.getName(), m.getProfileImageUrl(), title);
            }).orElse(null);
        }
        String birthday = (q.getDateOfBirth() != null && (q.isShowBirthday() || canSeePrivate))
                ? DateTimeFormatter.ofPattern("MM-dd").format(q.getDateOfBirth()) : null;

        return new ProfileView(
                target.getId(), target.getEmpId(), target.getName(), target.getEmail(), target.getRole().name(), target.getDepartment(),
                target.getCompany().getName(), target.getProfileImageUrl(), target.getCreatedAt(),
                self, canEditWork, canSeePrivate, birthday,
                new About(q.getHeadline(), q.getBio(), splitSkills(q.getSkills()), q.getPronouns(), q.getLinkedinUrl(), q.getGithubUrl(), q.getWebsiteUrl()),
                new Contact(q.getPhone(), q.getCity(), q.getCountry(), q.getTimezone(), q.getWorkMode()),
                new Work(q.getJobTitle(), q.getEmploymentType(), q.getDateOfJoining(), manager),
                canSeePrivate ? new Personal(q.getPersonalEmail(), q.getPersonalPhone(), q.getDateOfBirth(), q.isShowBirthday(), q.getGender(), q.getBloodGroup(), q.getAddress()) : null,
                canSeePrivate ? new Emergency(q.getEmergencyName(), q.getEmergencyRelation(), q.getEmergencyPhone()) : null,
                self ? completeness(target, q) : null);
    }

    /** How complete the person's own profile is, and what to add next. Weights add up to 100. */
    private Completeness completeness(User u, UserProfile p) {
        List<Missing> missing = new ArrayList<>();
        int score = 0;
        score += check(u.getProfileImageUrl() != null && !u.getProfileImageUrl().isBlank(), 15, "photo", "Add a profile photo", "about", missing);
        score += check(p.getHeadline() != null, 10, "headline", "Write a one-line headline", "about", missing);
        score += check(p.getBio() != null, 15, "bio", "Tell people a little about yourself", "about", missing);
        score += check(splitSkills(p.getSkills()).size() >= 3, 10, "skills", "Add at least three skills", "about", missing);
        score += check(p.getLinkedinUrl() != null || p.getGithubUrl() != null || p.getWebsiteUrl() != null, 5, "links", "Add a link (LinkedIn, GitHub or a website)", "about", missing);
        score += check(p.getPhone() != null, 5, "phone", "Add a work phone number", "contact", missing);
        score += check(p.getCity() != null, 10, "city", "Say where you are based", "contact", missing);
        score += check(p.getWorkMode() != null, 5, "workMode", "Say how you usually work (office, hybrid, remote)", "contact", missing);
        score += check(p.getDateOfBirth() != null, 5, "dob", "Add your date of birth", "personal", missing);
        score += check(p.getEmergencyName() != null && p.getEmergencyPhone() != null, 20, "emergency", "Add an emergency contact", "emergency", missing);
        return new Completeness(score, missing);
    }

    private static int check(boolean done, int weight, String key, String label, String section, List<Missing> missing) {
        if (done) return weight;
        missing.add(new Missing(key, label, section));
        return 0;
    }

    // ---------- change ----------

    @Transactional
    public ProfileView updateMe(ProfileUpdate r) {
        User me = currentUser();
        UserProfile p = profiles.findByUserIdAndCompanyId(me.getId(), companyId()).orElseGet(() -> new UserProfile(me.getId(), companyId()));

        if (r.name() != null) {
            String n = text("Name", r.name(), 100, false);
            if (n == null || n.length() < 2) throw new IllegalArgumentException("Name must be at least 2 characters.");
            me.setName(n);
            users.save(me);
        }
        if (r.headline() != null) p.setHeadline(text("Headline", r.headline(), 120, false));
        if (r.bio() != null) p.setBio(text("About", r.bio(), 600, true));
        if (r.skills() != null) p.setSkills(skills(r.skills()));
        if (r.pronouns() != null) p.setPronouns(text("Pronouns", r.pronouns(), 30, false));
        if (r.phone() != null) p.setPhone(phone("Work phone", r.phone()));
        if (r.city() != null) p.setCity(text("City", r.city(), 80, false));
        if (r.country() != null) p.setCountry(text("Country", r.country(), 80, false));
        if (r.timezone() != null) p.setTimezone(timezone(r.timezone()));
        if (r.workMode() != null) p.setWorkMode(choice("Work mode", r.workMode(), WORK_MODES));
        if (r.linkedinUrl() != null) p.setLinkedinUrl(url("LinkedIn link", r.linkedinUrl(), "linkedin.com"));
        if (r.githubUrl() != null) p.setGithubUrl(url("GitHub link", r.githubUrl(), "github.com"));
        if (r.websiteUrl() != null) p.setWebsiteUrl(url("Website link", r.websiteUrl(), null));
        if (r.showBirthday() != null) p.setShowBirthday(r.showBirthday());
        if (r.personalEmail() != null) p.setPersonalEmail(email("Personal email", r.personalEmail()));
        if (r.personalPhone() != null) p.setPersonalPhone(phone("Personal phone", r.personalPhone()));
        if (r.dateOfBirth() != null) p.setDateOfBirth(birthDate(r.dateOfBirth()));
        if (r.gender() != null) p.setGender(choice("Gender", r.gender(), GENDERS));
        if (r.bloodGroup() != null) p.setBloodGroup(choice("Blood group", r.bloodGroup(), BLOOD_GROUPS));
        if (r.address() != null) p.setAddress(text("Address", r.address(), 300, true));
        if (r.emergencyName() != null) p.setEmergencyName(text("Emergency contact name", r.emergencyName(), 100, false));
        if (r.emergencyRelation() != null) p.setEmergencyRelation(text("Relationship", r.emergencyRelation(), 50, false));
        if (r.emergencyPhone() != null) p.setEmergencyPhone(phone("Emergency contact phone", r.emergencyPhone()));
        if (p.getEmergencyPhone() != null && p.getEmergencyName() == null) throw new IllegalArgumentException("Add the emergency contact's name as well as their phone number.");
        p.touch();
        profiles.save(p);
        return view(me);
    }

    @Transactional
    public ProfileView updateWork(Long userId, WorkUpdate r) {
        User target = users.findByIdAndCompanyId(userId, companyId()).orElseThrow(() -> new ResourceNotFoundException("That person was not found."));
        UserProfile p = profiles.findByUserIdAndCompanyId(userId, companyId()).orElseGet(() -> new UserProfile(userId, companyId()));
        p.setJobTitle(text("Job title", r.jobTitle(), 100, false));
        p.setEmploymentType(choice("Employment type", r.employmentType(), EMPLOYMENT_TYPES));
        p.setDateOfJoining(joinDate(r.dateOfJoining()));
        if (r.reportsToUserId() != null) {
            if (r.reportsToUserId().equals(userId)) throw new IllegalArgumentException("A person cannot report to themselves.");
            User boss = users.findByIdAndCompanyId(r.reportsToUserId(), companyId()).orElseThrow(() -> new IllegalArgumentException("That manager was not found in your company."));
            if (boss.isFrozen()) throw new IllegalArgumentException("That manager's account is frozen.");
            p.setReportsToUserId(boss.getId());
        } else {
            p.setReportsToUserId(null);
        }
        p.touch();
        profiles.save(p);
        audit.recordCurrent(AuditAction.PROFILE_WORK_UPDATED, "USER", String.valueOf(userId), "Updated work details for " + target.getName());
        return view(target);
    }

    // ---------- people directory and celebrations ----------

    @Transactional(readOnly = true)
    public Directory directory(String q, String department, int page, int size) {
        int pageSize = Math.min(Math.max(size, 1), 60);
        int pageNo = Math.max(page, 0);
        Long cid = companyId();
        String term = q == null ? "" : q.strip().toLowerCase();
        String dept = department == null || department.isBlank() ? null : department.strip();

        StringBuilder where = new StringBuilder("from User u where u.company.id = :cid and u.frozen = false");
        if (!term.isEmpty()) where.append(" and (lower(u.name) like :q or lower(coalesce(u.department, '')) like :q"
                + " or u.id in (select p.userId from UserProfile p where p.companyId = :cid and (lower(coalesce(p.jobTitle, '')) like :q or lower(coalesce(p.headline, '')) like :q or lower(coalesce(p.skills, '')) like :q)))");
        if (dept != null) where.append(" and u.department = :dept");

        TypedQuery<Long> count = em.createQuery("select count(u) " + where, Long.class).setParameter("cid", cid);
        TypedQuery<User> list = em.createQuery("select u " + where + " order by u.name", User.class).setParameter("cid", cid);
        if (!term.isEmpty()) { String like = "%" + term.replace("%", "").replace("_", "") + "%"; count.setParameter("q", like); list.setParameter("q", like); }
        if (dept != null) { count.setParameter("dept", dept); list.setParameter("dept", dept); }
        list.setFirstResult(pageNo * pageSize).setMaxResults(pageSize);

        List<User> found = list.getResultList();
        Map<Long, UserProfile> byId = profiles.findAllByCompanyIdAndUserIdIn(cid, found.stream().map(User::getId).toList())
                .stream().collect(Collectors.toMap(UserProfile::getUserId, Function.identity()));
        List<PersonCard> cards = found.stream().map(u -> {
            UserProfile p = byId.get(u.getId());
            return new PersonCard(u.getId(), u.getName(), u.getRole().name(), u.getDepartment(),
                    p != null ? p.getJobTitle() : null, p != null ? p.getHeadline() : null,
                    p != null ? p.getCity() : null, p != null ? p.getWorkMode() : null, u.getProfileImageUrl());
        }).toList();
        List<String> departments = em.createQuery("select distinct u.department from User u where u.company.id = :cid and u.frozen = false and u.department is not null order by u.department", String.class)
                .setParameter("cid", cid).getResultList();
        return new Directory(cards, count.getSingleResult(), pageNo, pageSize, departments);
    }

    /** Birthdays (only for people who chose to show theirs) and work anniversaries in the next few days. */
    @Transactional(readOnly = true)
    public List<Celebration> celebrations(int days) {
        int window = Math.min(Math.max(days, 1), 60);
        LocalDate today = LocalDate.now();
        Map<Long, User> byId = users.findAllByCompanyId(companyId()).stream().filter(u -> !u.isFrozen())
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<Celebration> out = new ArrayList<>();
        for (UserProfile p : profiles.findAllByCompanyId(companyId())) {
            User u = byId.get(p.getUserId());
            if (u == null) continue;
            if (p.getDateOfBirth() != null && p.isShowBirthday()) {
                LocalDate next = nextOccurrence(MonthDay.from(p.getDateOfBirth()), today);
                if (!next.isAfter(today.plusDays(window))) out.add(new Celebration(u.getId(), u.getName(), u.getProfileImageUrl(), "BIRTHDAY", next, null));
            }
            if (p.getDateOfJoining() != null) {
                LocalDate next = nextOccurrence(MonthDay.from(p.getDateOfJoining()), today);
                int years = next.getYear() - p.getDateOfJoining().getYear();
                if (years >= 1 && !next.isAfter(today.plusDays(window))) out.add(new Celebration(u.getId(), u.getName(), u.getProfileImageUrl(), "ANNIVERSARY", next, years));
            }
        }
        out.sort(Comparator.comparing(Celebration::date).thenComparing(Celebration::name));
        return out;
    }

    private static LocalDate nextOccurrence(MonthDay md, LocalDate today) {
        LocalDate d = md.atYear(today.getYear());          // 29 February becomes 28 February in a non-leap year
        return d.isBefore(today) ? md.atYear(today.getYear() + 1) : d;
    }

    // ---------- helpers ----------

    private Long companyId() { return auth.currentCompanyId(); }

    private User currentUser() {
        return users.findByEmailAndCompanyId(auth.currentEmail(), companyId()).orElseThrow(() -> new AccessDeniedException("Please sign in again."));
    }
}
