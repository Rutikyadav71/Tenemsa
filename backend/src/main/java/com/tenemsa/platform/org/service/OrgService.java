package com.tenemsa.platform.org.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.org.model.*;
import com.tenemsa.platform.org.repository.*;
import com.tenemsa.platform.profile.model.UserProfile;
import com.tenemsa.platform.profile.repository.UserProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Departments, the reporting chart, and joiner/leaver checklists. */
@Service
public class OrgService {

    public record Step(String title, String owner, int dueDays) {}

    public static final Set<String> KINDS = Set.of("ONBOARDING", "OFFBOARDING");
    public static final Set<String> OWNERS = Set.of("EMPLOYEE", "MANAGER", "HR", "IT");

    private final ObjectMapper mapper = new ObjectMapper();
    private final DepartmentRepository departments;
    private final ChecklistTemplateRepository templates;
    private final ChecklistRepository checklists;
    private final ChecklistItemRepository items;
    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final NotificationService notifications;

    public OrgService(DepartmentRepository departments, ChecklistTemplateRepository templates, ChecklistRepository checklists,
                      ChecklistItemRepository items, UserRepository users, UserProfileRepository profiles, NotificationService notifications) {
        this.departments = departments; this.templates = templates; this.checklists = checklists; this.items = items;
        this.users = users; this.profiles = profiles; this.notifications = notifications;
    }

    // ---- departments -------------------------------------------------------------------------------------------

    private static String clean(String s) { return s == null ? "" : s.trim().replaceAll("\\s+", " "); }

    /** The first time a company looks, departments already typed on people become real departments. */
    @Transactional
    public List<Map<String, Object>> listDepartments(Long companyId) {
        List<User> everyone = users.findAllByCompanyId(companyId);
        if (departments.findByCompanyIdOrderByNameAsc(companyId).isEmpty()) {
            Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (User u : everyone) {
                String d = clean(u.getDepartment());
                if (!d.isEmpty() && d.length() <= 80 && seen.add(d)) { Department x = new Department(); x.setCompanyId(companyId); x.setName(d); departments.save(x); }
            }
        }
        Map<Long, User> byId = everyone.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Department d : departments.findByCompanyIdOrderByNameAsc(companyId)) {
            long count = everyone.stream().filter(u -> !u.isFrozen() && d.getName().equalsIgnoreCase(clean(u.getDepartment()))).count();
            User head = d.getHeadUserId() == null ? null : byId.get(d.getHeadUserId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId()); m.put("name", d.getName()); m.put("headUserId", head == null ? null : head.getId());
            m.put("headName", head == null ? null : head.getName()); m.put("people", count);
            out.add(m);
        }
        return out;
    }

    private void checkHead(Long companyId, Long headUserId) {
        if (headUserId != null && users.findByIdAndCompanyId(headUserId, companyId).isEmpty()) throw new IllegalArgumentException("Choose someone from your company as the head.");
    }

    @Transactional
    public Department createDepartment(Long companyId, String name, Long headUserId) {
        String n = clean(name);
        if (n.length() < 2 || n.length() > 80) throw new IllegalArgumentException("The department name needs 2 to 80 characters.");
        if (departments.existsByCompanyIdAndNameIgnoreCase(companyId, n)) throw new IllegalArgumentException("There is already a department called " + n + ".");
        checkHead(companyId, headUserId);
        Department d = new Department(); d.setCompanyId(companyId); d.setName(n); d.setHeadUserId(headUserId);
        return departments.save(d);
    }

    /** Renaming also renames it on everyone in it. */
    @Transactional
    public Department updateDepartment(Long companyId, Long id, String name, Long headUserId) {
        Department d = departments.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That department no longer exists."));
        String n = clean(name);
        if (n.length() < 2 || n.length() > 80) throw new IllegalArgumentException("The department name needs 2 to 80 characters.");
        if (!n.equalsIgnoreCase(d.getName()) && departments.existsByCompanyIdAndNameIgnoreCase(companyId, n)) throw new IllegalArgumentException("There is already a department called " + n + ".");
        checkHead(companyId, headUserId);
        String old = d.getName();
        if (!old.equals(n)) {
            List<User> in = users.findAllByCompanyId(companyId).stream().filter(u -> old.equalsIgnoreCase(clean(u.getDepartment()))).toList();
            in.forEach(u -> u.setDepartment(n));
            users.saveAll(in);
        }
        d.setName(n); d.setHeadUserId(headUserId);
        return departments.save(d);
    }

    @Transactional
    public Department removeDepartment(Long companyId, Long id) {
        Department d = departments.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That department no longer exists."));
        long people = users.findAllByCompanyId(companyId).stream().filter(u -> d.getName().equalsIgnoreCase(clean(u.getDepartment()))).count();
        if (people > 0) throw new IllegalArgumentException(d.getName() + " still has " + people + " " + (people == 1 ? "person" : "people") + ". Move them to another department first.");
        departments.delete(d);
        return d;
    }

    // ---- chart -------------------------------------------------------------------------------------------------

    /** Everyone active with their manager, job title and department. The page builds the tree. */
    public List<Map<String, Object>> chart(Long companyId) {
        List<User> all = users.findAllByCompanyId(companyId).stream().filter(u -> !u.isFrozen()).toList();
        Map<Long, UserProfile> prof = profiles.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));
        Set<Long> ids = all.stream().map(User::getId).collect(Collectors.toSet());
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : all) {
            UserProfile p = prof.get(u.getId());
            Long mgr = p == null ? null : p.getReportsToUserId();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", u.getId()); m.put("empId", u.getEmpId()); m.put("name", u.getName()); m.put("role", u.getRole().name());
            m.put("department", u.getDepartment()); m.put("jobTitle", p == null ? null : p.getJobTitle());
            m.put("managerUserId", mgr != null && ids.contains(mgr) && !mgr.equals(u.getId()) ? mgr : null);
            m.put("profileImageUrl", u.getProfileImageUrl());
            out.add(m);
        }
        return out;
    }

    // ---- templates ---------------------------------------------------------------------------------------------

    private static List<Step> defaults(String kind) {
        if ("OFFBOARDING".equals(kind)) return List.of(
                new Step("Accept the resignation and confirm the last day", "HR", 0),
                new Step("Hand over work, documents and passwords", "EMPLOYEE", 0),
                new Step("Return the laptop, badge and other equipment", "EMPLOYEE", 0),
                new Step("Reassign projects, tasks and reports", "MANAGER", 0),
                new Step("Hold the exit interview", "HR", 1),
                new Step("Remove access to systems and tools", "IT", 1),
                new Step("Settle leave balance and final payment", "HR", 3),
                new Step("Freeze the account in Tenemsa", "HR", 3));
        return List.of(
                new Step("Set up laptop, email and accounts", "IT", 0),
                new Step("Sign the joining documents", "EMPLOYEE", 1),
                new Step("Add to teams, projects and chat", "MANAGER", 1),
                new Step("Complete your profile and emergency contact", "EMPLOYEE", 3),
                new Step("Walk through leave policy and holidays", "HR", 3),
                new Step("Meet the team and your buddy", "MANAGER", 3),
                new Step("Agree the first 30 days goals", "MANAGER", 7),
                new Step("Check in at the end of week one", "MANAGER", 7));
    }

    public List<Step> template(Long companyId, String kind) {
        requireKind(kind);
        return templates.findByCompanyIdAndKind(companyId, kind).map(t -> {
            try { return mapper.readValue(t.getItemsJson(), new TypeReference<List<Step>>() {}); } catch (Exception e) { return defaults(kind); }
        }).orElseGet(() -> defaults(kind));
    }

    @Transactional
    public List<Step> saveTemplate(Long companyId, String kind, List<Step> steps) {
        requireKind(kind);
        if (steps == null || steps.isEmpty() || steps.size() > 30) throw new IllegalArgumentException("A checklist needs 1 to 30 steps.");
        List<Step> clean = new ArrayList<>();
        for (Step s : steps) {
            String t = clean(s.title());
            if (t.length() < 2 || t.length() > 160) throw new IllegalArgumentException("Each step needs a title of 2 to 160 characters.");
            if (s.owner() == null || !OWNERS.contains(s.owner())) throw new IllegalArgumentException("Choose who does each step.");
            if (s.dueDays() < 0 || s.dueDays() > 365) throw new IllegalArgumentException("Due days must be between 0 and 365.");
            clean.add(new Step(t, s.owner(), s.dueDays()));
        }
        ChecklistTemplate t = templates.findByCompanyIdAndKind(companyId, kind).orElseGet(() -> { ChecklistTemplate x = new ChecklistTemplate(); x.setCompanyId(companyId); x.setKind(kind); return x; });
        try { t.setItemsJson(mapper.writeValueAsString(clean)); } catch (Exception e) { throw new IllegalStateException(e); }
        templates.save(t);
        return clean;
    }

    private static void requireKind(String kind) { if (kind == null || !KINDS.contains(kind)) throw new IllegalArgumentException("Choose onboarding or offboarding."); }

    // ---- checklists --------------------------------------------------------------------------------------------

    @Transactional
    public Checklist start(Long companyId, Long userId, String kind, LocalDate startDate, String by) {
        requireKind(kind);
        User person = users.findByIdAndCompanyId(userId, companyId).orElseThrow(() -> new IllegalArgumentException("That person is not in your company."));
        LocalDate start = startDate == null ? LocalDate.now() : startDate;
        if (start.isBefore(LocalDate.now().minusDays(90)) || start.isAfter(LocalDate.now().plusDays(365))) throw new IllegalArgumentException("Choose a start date within the last 90 days or the next year.");
        List<Checklist> mine = checklists.findByCompanyIdAndUserIdOrderByIdDesc(companyId, userId).stream().filter(c -> kind.equals(c.getKind())).toList();
        if (!mine.isEmpty()) {
            List<ChecklistItem> its = items.findByCompanyIdAndChecklistIdInOrderBySortOrderAscIdAsc(companyId, mine.stream().map(Checklist::getId).toList());
            Set<Long> open = its.stream().filter(i -> !i.isDone()).map(ChecklistItem::getChecklistId).collect(Collectors.toSet());
            if (!open.isEmpty()) throw new IllegalArgumentException(person.getName() + " already has an open " + kind.toLowerCase() + " checklist.");
        }
        Checklist c = new Checklist();
        c.setCompanyId(companyId); c.setUserId(userId); c.setKind(kind); c.setStartDate(start); c.setCreatedBy(by);
        c = checklists.save(c);
        int order = 0;
        for (Step s : template(companyId, kind)) {
            ChecklistItem i = new ChecklistItem();
            i.setChecklistId(c.getId()); i.setCompanyId(companyId); i.setTitle(s.title()); i.setOwner(s.owner());
            i.setDueDate(start.plusDays(s.dueDays())); i.setSortOrder(order++);
            items.save(i);
        }
        if (person.getEmpId() != null) {
            try { notifications.sendInAppOnly(companyId, List.of(person.getEmpId()), "CHECKLIST",
                    "ONBOARDING".equals(kind) ? "Your onboarding checklist is ready." : "Your offboarding checklist has been started."); }
            catch (RuntimeException ignored) { /* the checklist matters more than the notice */ }
        }
        return c;
    }

    private Map<String, Object> view(Checklist c, List<ChecklistItem> its, Map<Long, User> who, boolean withItems) {
        User u = who.get(c.getUserId());
        long done = its.stream().filter(ChecklistItem::isDone).count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId()); m.put("userId", c.getUserId()); m.put("name", u == null ? "Former member" : u.getName());
        m.put("department", u == null ? null : u.getDepartment()); m.put("kind", c.getKind()); m.put("startDate", c.getStartDate().toString());
        m.put("total", its.size()); m.put("done", done); m.put("complete", !its.isEmpty() && done == its.size());
        if (withItems) {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (ChecklistItem i : its) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("id", i.getId()); r.put("title", i.getTitle()); r.put("owner", i.getOwner());
                r.put("dueDate", i.getDueDate() == null ? null : i.getDueDate().toString()); r.put("done", i.isDone());
                r.put("doneBy", i.getDoneBy()); r.put("doneAt", i.getDoneAt());
                rows.add(r);
            }
            m.put("items", rows);
        }
        return m;
    }

    private List<Map<String, Object>> views(Long companyId, List<Checklist> list, boolean withItems) {
        if (list.isEmpty()) return List.of();
        Map<Long, List<ChecklistItem>> byList = items.findByCompanyIdAndChecklistIdInOrderBySortOrderAscIdAsc(companyId, list.stream().map(Checklist::getId).toList())
                .stream().collect(Collectors.groupingBy(ChecklistItem::getChecklistId));
        Map<Long, User> who = users.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        return list.stream().map(c -> view(c, byList.getOrDefault(c.getId(), List.of()), who, withItems)).toList();
    }

    public List<Map<String, Object>> listAll(Long companyId) { return views(companyId, checklists.findByCompanyIdOrderByIdDesc(companyId), false); }
    public List<Map<String, Object>> listFor(Long companyId, Long userId) { return views(companyId, checklists.findByCompanyIdAndUserIdOrderByIdDesc(companyId, userId), true); }

    public Map<String, Object> detail(Long companyId, Long id) {
        Checklist c = checklists.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That checklist no longer exists."));
        return views(companyId, List.of(c), true).get(0);
    }

    public Optional<Checklist> find(Long companyId, Long id) { return checklists.findByIdAndCompanyId(id, companyId); }

    /** Who may tick a step: HR/admins always, the person for their own steps, their manager for manager steps. */
    @Transactional
    public Map<String, Object> setDone(Long companyId, Long itemId, boolean done, User caller, boolean isManagerOfAll) {
        ChecklistItem i = items.findByIdAndCompanyId(itemId, companyId).orElseThrow(() -> new IllegalArgumentException("That step no longer exists."));
        Checklist c = checklists.findByIdAndCompanyId(i.getChecklistId(), companyId).orElseThrow(() -> new IllegalArgumentException("That checklist no longer exists."));
        boolean allowed = isManagerOfAll
                || ("EMPLOYEE".equals(i.getOwner()) && c.getUserId().equals(caller.getId()))
                || ("MANAGER".equals(i.getOwner()) && profiles.findByUserIdAndCompanyId(c.getUserId(), companyId).map(p -> caller.getId().equals(p.getReportsToUserId())).orElse(false));
        if (!allowed) throw new org.springframework.security.access.AccessDeniedException("This step belongs to someone else.");
        i.setDone(done); i.setDoneBy(done ? caller.getName() : null); i.setDoneAt(done ? LocalDateTime.now() : null);
        items.save(i);
        return detail(companyId, c.getId());
    }
}
