package com.tenemsa.platform.recruitment.service;

import com.tenemsa.platform.performance.service.PeopleLookup;
import com.tenemsa.platform.recruitment.model.Candidate;
import com.tenemsa.platform.recruitment.model.CandidateNote;
import com.tenemsa.platform.recruitment.model.JobOpening;
import com.tenemsa.platform.recruitment.repository.CandidateNoteRepository;
import com.tenemsa.platform.recruitment.repository.CandidateRepository;
import com.tenemsa.platform.recruitment.repository.JobOpeningRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Hiring: job openings, the candidates for each, a stage pipeline and interview feedback. Only admins and HR use it. */
@Service
public class RecruitmentService {

    public static final List<String> STAGES = List.of("APPLIED", "SCREEN", "INTERVIEW", "OFFER", "HIRED", "REJECTED");
    public static final Set<String> ORIGINS = Set.of("CAREERS", "REFERRAL", "LINKEDIN", "AGENCY", "OTHER");
    public static final Set<String> TYPES = Set.of("FULL_TIME", "PART_TIME", "CONTRACT", "INTERN");
    public static final Set<String> OPENING_STATUS = Set.of("DRAFT", "OPEN", "CLOSED");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$");

    public record OpeningInput(String title, String department, String location, String employmentType, String description, String status,
                               String workMode, Integer salaryMin, Integer salaryMax, String salaryCurrency, String salaryPeriod) {}
    public static final Set<String> WORK_MODES = Set.of("ONSITE", "HYBRID", "REMOTE");
    public static final Set<String> CURRENCIES = Set.of("INR", "USD", "EUR", "GBP", "AED", "SGD", "AUD", "CAD");
    public static final Set<String> PERIODS = Set.of("YEAR", "MONTH", "HOUR");
    public record CandidateInput(Long openingId, String name, String email, String phone, String origin) {}

    private final JobOpeningRepository openings; private final CandidateRepository candidates; private final CandidateNoteRepository notes; private final PeopleLookup people;
    private final com.tenemsa.platform.interviews.service.InterviewPurger interviewPurger;
    private final CvService cvService;

    public RecruitmentService(JobOpeningRepository openings, CandidateRepository candidates, CandidateNoteRepository notes, PeopleLookup people,
                              com.tenemsa.platform.interviews.service.InterviewPurger interviewPurger, CvService cvService) {
        this.openings = openings; this.candidates = candidates; this.notes = notes; this.people = people; this.interviewPurger = interviewPurger; this.cvService = cvService;
    }

    private static String text(String s, int min, int max, String what) {
        String t = s == null ? "" : s.trim();
        if (t.length() < min || t.length() > max) throw new IllegalArgumentException(what + " needs " + min + " to " + max + " characters.");
        return t;
    }
    private static String optional(String s, int max, String what) {
        String t = s == null ? "" : s.trim();
        if (t.length() > max) throw new IllegalArgumentException("Keep " + what + " under " + max + " characters.");
        return t.isEmpty() ? null : t;
    }
    private JobOpening opening(Long companyId, Long id) { return openings.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That opening no longer exists.")); }
    private Candidate candidate(Long companyId, Long id) { return candidates.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That candidate no longer exists.")); }

    // ---- openings ----
    @Transactional
    public JobOpening createOpening(Long companyId, int by, OpeningInput in) {
        JobOpening o = new JobOpening();
        o.setCompanyId(companyId); o.setCreatedByEmpId(by); o.setStatus("DRAFT");
        applyOpening(o, in, true);
        return openings.save(o);
    }

    @Transactional
    public JobOpening updateOpening(Long companyId, Long id, OpeningInput in) { JobOpening o = opening(companyId, id); applyOpening(o, in, false); return openings.save(o); }

    private void applyOpening(JobOpening o, OpeningInput in, boolean creating) {
        if (creating || in.title() != null) o.setTitle(text(in.title(), 3, 120, "The job title"));
        if (creating || in.description() != null) o.setDescription(text(in.description(), 10, 4000, "The description"));
        if (creating || in.employmentType() != null) { String t = in.employmentType() == null ? "" : in.employmentType().toUpperCase(); if (!TYPES.contains(t)) throw new IllegalArgumentException("Choose an employment type."); o.setEmploymentType(t); }
        if (in.department() != null) o.setDepartment(optional(in.department(), 80, "the department"));
        if (in.location() != null) o.setLocation(optional(in.location(), 80, "the location"));
        if (in.workMode() != null && !in.workMode().isBlank()) {
            String w = in.workMode().trim().toUpperCase();
            if (!WORK_MODES.contains(w)) throw new IllegalArgumentException("Choose on-site, hybrid or remote.");
            o.setWorkMode(w);
        }
        // The salary fields travel as a group: sent with a period, they replace the old range (both empty clears it).
        if (in.salaryPeriod() != null && !in.salaryPeriod().isBlank()) {
            Integer lo = in.salaryMin(), hi = in.salaryMax();
            if (lo == null && hi == null) { o.setSalaryMin(null); o.setSalaryMax(null); o.setSalaryCurrency(null); o.setSalaryPeriod(null); }
            else {
                String cur = in.salaryCurrency() == null ? "" : in.salaryCurrency().trim().toUpperCase(), per = in.salaryPeriod().trim().toUpperCase();
                if (lo == null || hi == null) throw new IllegalArgumentException("Enter both the lowest and the highest pay, or leave both empty.");
                if (lo <= 0 || hi < lo || hi > 1_000_000_000) throw new IllegalArgumentException("The pay range is not valid: the highest must be at least the lowest.");
                if (!CURRENCIES.contains(cur)) throw new IllegalArgumentException("Choose a currency.");
                if (!PERIODS.contains(per)) throw new IllegalArgumentException("Choose per year, per month or per hour.");
                o.setSalaryMin(lo); o.setSalaryMax(hi); o.setSalaryCurrency(cur); o.setSalaryPeriod(per);
            }
        }
        if (in.status() != null) {
            String s = in.status().toUpperCase();
            if (!OPENING_STATUS.contains(s)) throw new IllegalArgumentException("Choose draft, open or closed.");
            o.setStatus(s); o.setClosedAt("CLOSED".equals(s) ? (o.getClosedAt() == null ? LocalDateTime.now() : o.getClosedAt()) : null);
        }
    }

    @Transactional
    public void deleteOpening(Long companyId, Long id) {
        JobOpening o = opening(companyId, id);
        interviewPurger.forOpening(companyId, id);
        for (Candidate c : candidates.findByCompanyIdAndOpeningIdOrderByIdDesc(companyId, id)) { notes.deleteByCompanyIdAndCandidateId(companyId, c.getId()); cvService.purge(companyId, c.getId()); }
        candidates.deleteByCompanyIdAndOpeningId(companyId, id);
        openings.delete(o);
    }

    public List<Map<String, Object>> listOpenings(Long companyId, String status) {
        Map<Long, Map<String, Long>> counts = new HashMap<>();
        for (Candidate c : candidates.findByCompanyId(companyId)) counts.computeIfAbsent(c.getOpeningId(), k -> new HashMap<>()).merge(c.getStage(), 1L, Long::sum);
        List<Map<String, Object>> out = new ArrayList<>();
        for (JobOpening o : openings.findByCompanyIdOrderByIdDesc(companyId)) {
            if (status != null && !status.isBlank() && !status.equalsIgnoreCase(o.getStatus())) continue;
            Map<String, Long> by = counts.getOrDefault(o.getId(), Map.of());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId()); m.put("title", o.getTitle()); m.put("department", o.getDepartment()); m.put("location", o.getLocation()); m.put("employmentType", o.getEmploymentType());
            m.put("description", o.getDescription()); m.put("status", o.getStatus()); m.put("createdAt", o.getCreatedAt().toString());
            m.put("workMode", o.getWorkMode()); m.put("salaryMin", o.getSalaryMin()); m.put("salaryMax", o.getSalaryMax()); m.put("salaryCurrency", o.getSalaryCurrency()); m.put("salaryPeriod", o.getSalaryPeriod());
            Map<String, Long> stages = new LinkedHashMap<>(); for (String s : STAGES) stages.put(s, by.getOrDefault(s, 0L));
            m.put("stages", stages); m.put("candidates", by.values().stream().mapToLong(Long::longValue).sum());
            out.add(m);
        }
        return out;
    }

    // ---- candidates ----
    @Transactional
    public Candidate addCandidate(Long companyId, CandidateInput in) {
        if (in.openingId() == null) throw new IllegalArgumentException("Choose the job opening.");
        JobOpening o = opening(companyId, in.openingId());
        if (!"OPEN".equals(o.getStatus())) throw new IllegalArgumentException("This opening is " + o.getStatus().toLowerCase() + ". Open it before adding candidates.");
        String email = text(in.email(), 5, 160, "The email").toLowerCase();
        if (!EMAIL.matcher(email).matches()) throw new IllegalArgumentException("Enter a valid email address.");
        if (candidates.existsByOpeningIdAndEmailIgnoreCase(o.getId(), email)) throw new IllegalArgumentException("This person has already applied for this opening.");
        String origin = in.origin() == null || in.origin().isBlank() ? "OTHER" : in.origin().toUpperCase();
        if (!ORIGINS.contains(origin)) throw new IllegalArgumentException("Choose where the candidate came from.");
        Candidate c = new Candidate();
        c.setCompanyId(companyId); c.setOpeningId(o.getId()); c.setFullName(text(in.name(), 2, 120, "The name")); c.setEmail(email);
        c.setPhone(optional(in.phone(), 30, "the phone number")); c.setOrigin(origin); c.setStage("APPLIED");
        return candidates.save(c);
    }

    @Transactional
    public Candidate moveStage(Long companyId, Long id, String stage, String reason) {
        Candidate c = candidate(companyId, id);
        String to = stage == null ? "" : stage.toUpperCase();
        if (!STAGES.contains(to)) throw new IllegalArgumentException("Choose a stage.");
        String from = c.getStage();
        if (from.equals(to)) return c;
        if ("HIRED".equals(from)) throw new IllegalArgumentException("This candidate was already hired.");
        if ("REJECTED".equals(from) && !"APPLIED".equals(to)) throw new IllegalArgumentException("A rejected candidate can only be moved back to applied.");
        if ("HIRED".equals(to) && !"OFFER".equals(from)) throw new IllegalArgumentException("Make an offer before marking someone as hired.");
        if ("REJECTED".equals(to)) {
            String r = reason == null ? "" : reason.trim();
            if (r.length() < 3 || r.length() > 200) throw new IllegalArgumentException("Give a reason for rejecting, up to 200 characters.");
            c.setRejectReason(r);
        } else c.setRejectReason(null);
        c.setStage(to); c.setUpdatedAt(LocalDateTime.now());
        return candidates.save(c);
    }

    @Transactional
    public CandidateNote addNote(Long companyId, Long id, int by, String kind, Integer score, String body) {
        candidate(companyId, id);
        String k = kind == null ? "NOTE" : kind.toUpperCase();
        if (!k.equals("NOTE") && !k.equals("INTERVIEW")) throw new IllegalArgumentException("Choose note or interview feedback.");
        if (score != null && (!k.equals("INTERVIEW") || score < 1 || score > 5)) throw new IllegalArgumentException("A score from 1 to 5 goes with interview feedback.");
        CandidateNote n = new CandidateNote();
        n.setCandidateId(id); n.setCompanyId(companyId); n.setAuthorEmpId(by); n.setKind(k); n.setScore(score); n.setBody(text(body, 2, 1500, "The note"));
        return notes.save(n);
    }

    @Transactional
    public void deleteCandidate(Long companyId, Long id) { Candidate c = candidate(companyId, id); interviewPurger.forCandidate(companyId, id); cvService.purge(companyId, id); notes.deleteByCompanyIdAndCandidateId(companyId, id); candidates.delete(c); }

    private Double average(List<CandidateNote> ns) {
        OptionalDouble avg = ns.stream().filter(n -> n.getScore() != null).mapToInt(CandidateNote::getScore).average();
        return avg.isPresent() ? Math.round(avg.getAsDouble() * 10) / 10.0 : null;
    }

    public List<Map<String, Object>> listCandidates(Long companyId, Long openingId, String stage, String q) {
        opening(companyId, openingId);
        String needle = q == null ? "" : q.trim().toLowerCase();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Candidate c : candidates.findByCompanyIdAndOpeningIdOrderByIdDesc(companyId, openingId)) {
            if (stage != null && !stage.isBlank() && !stage.equalsIgnoreCase(c.getStage())) continue;
            if (!needle.isEmpty() && !c.getFullName().toLowerCase().contains(needle) && !c.getEmail().contains(needle)) continue;
            List<CandidateNote> ns = notes.findByCompanyIdAndCandidateIdOrderByIdAsc(companyId, c.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId()); m.put("name", c.getFullName()); m.put("email", c.getEmail()); m.put("phone", c.getPhone()); m.put("origin", c.getOrigin()); m.put("stage", c.getStage());
            m.put("rejectReason", c.getRejectReason()); m.put("appliedAt", c.getCreatedAt().toString()); m.put("updatedAt", c.getUpdatedAt().toString());
            m.put("averageScore", average(ns)); m.put("notes", ns.size());
            out.add(m);
        }
        return out;
    }

    /** What the invitation needs for a hired candidate: name, email and the department of the opening. Only a HIRED candidate can be invited. */
    public record HireInfo(String name, String email, String department) {}

    public HireInfo hireInfo(Long companyId, Long id) {
        Candidate c = candidate(companyId, id);
        if (!"HIRED".equals(c.getStage())) throw new IllegalArgumentException("Move the candidate to Hired before inviting them to join.");
        return new HireInfo(c.getFullName(), c.getEmail(), opening(companyId, c.getOpeningId()).getDepartment());
    }

    public Map<String, Object> candidateDetail(Long companyId, Long id) {
        Candidate c = candidate(companyId, id);
        JobOpening o = opening(companyId, c.getOpeningId());
        List<CandidateNote> ns = notes.findByCompanyIdAndCandidateIdOrderByIdAsc(companyId, id);
        Map<Integer, String> names = people.names(companyId, ns.stream().map(CandidateNote::getAuthorEmpId).collect(Collectors.toSet()));
        Map<String, Object> m = new LinkedHashMap<>(listCandidates(companyId, o.getId(), null, c.getEmail()).stream().filter(x -> id.equals(x.get("id"))).findFirst().orElse(Map.of()));
        m.put("openingId", o.getId()); m.put("opening", o.getTitle());
        m.put("cv", cvService.meta(companyId, id).map(v -> Map.of("fileName", v.getFileName(), "sizeBytes", v.getSizeBytes())).orElse(null));
        m.put("history", ns.stream().map(n -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", n.getId()); x.put("kind", n.getKind()); x.put("score", n.getScore()); x.put("body", n.getBody()); x.put("author", names.getOrDefault(n.getAuthorEmpId(), "Former member")); x.put("at", n.getCreatedAt().toString());
            return x;
        }).toList());
        return m;
    }

    public Map<String, Object> summary(Long companyId) {
        List<JobOpening> os = openings.findByCompanyIdOrderByIdDesc(companyId);
        List<Candidate> cs = candidates.findByCompanyId(companyId);
        LocalDateTime since = LocalDateTime.now().minusDays(90);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("openOpenings", os.stream().filter(o -> "OPEN".equals(o.getStatus())).count());
        m.put("activeCandidates", cs.stream().filter(c -> !"HIRED".equals(c.getStage()) && !"REJECTED".equals(c.getStage())).count());
        m.put("interviewing", cs.stream().filter(c -> "INTERVIEW".equals(c.getStage())).count());
        m.put("offers", cs.stream().filter(c -> "OFFER".equals(c.getStage())).count());
        m.put("hiredLast90Days", cs.stream().filter(c -> "HIRED".equals(c.getStage()) && c.getUpdatedAt().isAfter(since)).count());
        return m;
    }
}
