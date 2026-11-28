package com.tenemsa.platform.interviews.service;

import com.tenemsa.platform.connections.model.Connection;
import com.tenemsa.platform.connections.provider.ConnectorProvider;
import com.tenemsa.platform.connections.provider.MeetingCapable;
import com.tenemsa.platform.connections.service.ConnectionException;
import com.tenemsa.platform.connections.service.ConnectionService;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.interviews.model.Interview;
import com.tenemsa.platform.interviews.model.InterviewFeedback;
import com.tenemsa.platform.interviews.model.InterviewPanelMember;
import com.tenemsa.platform.interviews.repository.InterviewFeedbackRepository;
import com.tenemsa.platform.interviews.repository.InterviewPanelRepository;
import com.tenemsa.platform.interviews.repository.InterviewRepository;
import com.tenemsa.platform.mail.EmailService;
import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.recruitment.model.Candidate;
import com.tenemsa.platform.recruitment.model.JobOpening;
import com.tenemsa.platform.recruitment.repository.CandidateRepository;
import com.tenemsa.platform.recruitment.repository.JobOpeningRepository;
import com.tenemsa.platform.recruitment.service.RecruitmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Interviews: HR schedules a round for a candidate with a panel of colleagues, optionally creating a Zoom, Google Meet or
 * Teams meeting through the company's connected app. Each panel member then fills in a scorecard, and a report pulls the
 * scorecards together. The report supports a decision; a person still makes it.
 */
@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);
    public static final Set<String> MODES = Set.of("MEET", "ZOOM", "TEAMS", "ONSITE", "PHONE", "OTHER");
    static final Map<String, String> PROVIDER = Map.of("MEET", "google_meet", "ZOOM", "zoom", "TEAMS", "microsoft_teams");
    public static final Set<String> RECOMMENDATIONS = Set.of("STRONG_YES", "YES", "NO", "STRONG_NO");
    private static final Map<String, Integer> REC_SCORE = Map.of("STRONG_YES", 2, "YES", 1, "NO", -1, "STRONG_NO", -2);

    public record ScheduleInput(Long candidateId, String round, String startsAt, Integer durationMin, String mode,
                                List<Integer> interviewers, String location, String meetingUrl, String notes) {}
    public record FeedbackInput(Integer rating, String recommendation, String strengths, String concerns, String notes) {}

    @Value("${interviews.display-zone:Asia/Kolkata}") private String displayZone;
    @Value("${app.frontend-url:http://localhost:5173}") private String frontendUrl;

    private final InterviewRepository interviews; private final InterviewPanelRepository panel; private final InterviewFeedbackRepository feedback;
    private final CandidateRepository candidates; private final JobOpeningRepository openings; private final UserRepository users;
    private final ConnectionService connections; private final NotificationService notifications; private final EmailService email;
    private final RecruitmentService recruitment;

    public InterviewService(InterviewRepository interviews, InterviewPanelRepository panel, InterviewFeedbackRepository feedback,
                            CandidateRepository candidates, JobOpeningRepository openings, UserRepository users, ConnectionService connections,
                            NotificationService notifications, EmailService email, RecruitmentService recruitment) {
        this.interviews = interviews; this.panel = panel; this.feedback = feedback; this.candidates = candidates; this.openings = openings;
        this.users = users; this.connections = connections; this.notifications = notifications; this.email = email; this.recruitment = recruitment;
    }

    // ------------------------------------------------------------------ schedule

    @Transactional
    public Interview schedule(Long companyId, int byEmp, Long byUserId, ScheduleInput in) {
        Candidate cand = candidates.findByIdAndCompanyId(in.candidateId() == null ? -1L : in.candidateId(), companyId)
                .orElseThrow(() -> new IllegalArgumentException("That candidate was not found."));
        if ("HIRED".equals(cand.getStage()) || "REJECTED".equals(cand.getStage())) throw new IllegalArgumentException("This candidate is " + cand.getStage().toLowerCase() + ". Move them back into the pipeline to schedule an interview.");
        String round = in.round() == null ? "" : in.round().trim();
        if (round.length() < 2 || round.length() > 60) throw new IllegalArgumentException("Name the round, for example \"Technical round\" (2 to 60 characters).");
        String mode = in.mode() == null ? "" : in.mode().trim().toUpperCase();
        if (!MODES.contains(mode)) throw new IllegalArgumentException("Choose how the interview will happen.");
        int minutes = in.durationMin() == null ? 45 : in.durationMin();
        if (minutes < 15 || minutes > 480) throw new IllegalArgumentException("An interview lasts between 15 minutes and 8 hours.");
        LocalDateTime start = parseStart(in.startsAt());
        if (start.isBefore(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5))) throw new IllegalArgumentException("Pick a time in the future.");
        List<Integer> panelIds = cleanPanel(companyId, in.interviewers());
        assertFree(companyId, panelIds, start, minutes, null);
        String location = clip(in.location(), 200, "The location");
        String notes = clip(in.notes(), 1000, "The notes");

        Interview i = new Interview();
        i.setCompanyId(companyId); i.setCandidateId(cand.getId()); i.setOpeningId(cand.getOpeningId());
        i.setRoundName(round); i.setStartsAt(start); i.setDurationMin(minutes); i.setMeetingMode(mode);
        i.setLocation(location); i.setNotes(notes); i.setStatus("SCHEDULED"); i.setCreatedByEmpId(byEmp);
        Map<Integer, User> people = peopleOf(companyId, panelIds);
        applyMeeting(i, companyId, byUserId, in.meetingUrl(), cand, people, true);
        try {
            interviews.save(i);
            for (Integer e : panelIds) { InterviewPanelMember m = new InterviewPanelMember(); m.setInterviewId(i.getId()); m.setEmpId(e); panel.save(m); }
        } catch (RuntimeException e) {
            cancelExternal(i, companyId, byUserId);   // do not leave a meeting nobody knows about
            throw e;
        }
        if ("APPLIED".equals(cand.getStage()) || "SCREEN".equals(cand.getStage())) {
            try { recruitment.moveStage(companyId, cand.getId(), "INTERVIEW", null); } catch (IllegalArgumentException ignored) { /* stage rules said no; the interview still stands */ }
        }
        announce(i, cand, people, "scheduled", "Interview scheduled");
        return i;
    }

    @Transactional
    public Interview reschedule(Long companyId, Long id, Long byUserId, String startsAt, Integer durationMin) {
        Interview i = interview(companyId, id);
        if (!"SCHEDULED".equals(i.getStatus())) throw new IllegalArgumentException("Only a scheduled interview can be moved.");
        LocalDateTime start = parseStart(startsAt);
        int minutes = durationMin == null ? i.getDurationMin() : durationMin;
        if (minutes < 15 || minutes > 480) throw new IllegalArgumentException("An interview lasts between 15 minutes and 8 hours.");
        if (start.isBefore(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5))) throw new IllegalArgumentException("Pick a time in the future.");
        List<Integer> panelIds = panel.findByInterviewId(id).stream().map(InterviewPanelMember::getEmpId).toList();
        assertFree(companyId, panelIds, start, minutes, id);
        Candidate cand = candidates.findByIdAndCompanyId(i.getCandidateId(), companyId).orElseThrow(() -> new IllegalArgumentException("That candidate was not found."));
        Map<Integer, User> people = peopleOf(companyId, panelIds);

        String oldExternal = i.getExternalId(); String oldUrl = i.getMeetingUrl();
        i.setStartsAt(start); i.setDurationMin(minutes); i.setUpdatedAt(LocalDateTime.now());
        if (PROVIDER.containsKey(i.getMeetingMode())) {
            Interview old = new Interview(); old.setMeetingMode(i.getMeetingMode()); old.setExternalId(oldExternal);
            applyMeeting(i, companyId, byUserId, null, cand, people, true);   // make the new meeting first, then drop the old one
            cancelExternal(old, companyId, byUserId);
        } else { i.setExternalId(oldExternal); i.setMeetingUrl(oldUrl); }
        interviews.save(i);
        announce(i, cand, people, "moved to a new time", "Interview rescheduled");
        return i;
    }

    @Transactional
    public Interview cancel(Long companyId, Long id, Long byUserId) {
        Interview i = interview(companyId, id);
        if (!"SCHEDULED".equals(i.getStatus())) throw new IllegalArgumentException("Only a scheduled interview can be cancelled.");
        i.setStatus("CANCELLED"); i.setUpdatedAt(LocalDateTime.now());
        interviews.save(i);
        cancelExternal(i, companyId, byUserId);
        Candidate cand = candidates.findByIdAndCompanyId(i.getCandidateId(), companyId).orElse(null);
        List<Integer> ids = panel.findByInterviewId(id).stream().map(InterviewPanelMember::getEmpId).toList();
        if (cand != null) announce(i, cand, peopleOf(companyId, ids), "cancelled", "Interview cancelled");
        return i;
    }

    @Transactional
    public Interview setOutcome(Long companyId, Long id, String outcome) {
        Interview i = interview(companyId, id);
        String o = outcome == null ? "" : outcome.trim().toUpperCase();
        if (!o.equals("COMPLETED") && !o.equals("NO_SHOW")) throw new IllegalArgumentException("Choose completed or no-show.");
        if (!"SCHEDULED".equals(i.getStatus()) && !"COMPLETED".equals(i.getStatus()) && !"NO_SHOW".equals(i.getStatus())) throw new IllegalArgumentException("A cancelled interview cannot be closed.");
        i.setStatus(o); i.setUpdatedAt(LocalDateTime.now());
        return interviews.save(i);
    }

    // ------------------------------------------------------------------ meeting links

    /** Creates the online meeting for Zoom/Meet/Teams modes (or accepts a pasted link for the others). */
    private void applyMeeting(Interview i, Long companyId, Long byUserId, String pastedUrl, Candidate cand, Map<Integer, User> people, boolean create) {
        String code = PROVIDER.get(i.getMeetingMode());
        if (code == null) {
            String url = pastedUrl == null ? "" : pastedUrl.trim();
            if (!url.isEmpty() && !(url.startsWith("https://") || url.startsWith("http://"))) throw new IllegalArgumentException("The meeting link must start with https://.");
            if (url.length() > 500) throw new IllegalArgumentException("The meeting link is too long.");
            i.setMeetingUrl(url.isEmpty() ? null : url); i.setExternalId(null);
            return;
        }
        ConnectorProvider p = connections.providerOf(code).orElseThrow(() -> new ConnectionException(404, "That meeting app is not available."));
        if (!(p instanceof MeetingCapable maker)) throw new ConnectionException(404, "That app cannot create meetings.");
        Connection c = connections.companyConnection(companyId, code)
                .or(() -> byUserId == null ? Optional.empty() : connections.connectionOf(companyId, byUserId, code)
                        .filter(x -> "ACTIVE".equals(x.getStatus()) && connections.isEnabled(companyId, code)))
                .orElseThrow(() -> new ConnectionException(409, p.label() + " is not connected. An admin can connect it for the company under Connected apps, or you can connect your own account there. You can also choose another way to meet."));
        List<String> guests = new ArrayList<>();
        if (cand.getEmail() != null) guests.add(cand.getEmail());
        for (User u : people.values()) if (u.getEmail() != null) guests.add(u.getEmail());
        String title = i.getRoundName() + " - " + cand.getFullName();
        MeetingCapable.MeetingLink link = maker.createMeeting(connections.tokenFor(c),
                new MeetingCapable.MeetingRequest(title, "Interview scheduled with Tenemsa.", i.getStartsAt().toInstant(ZoneOffset.UTC), i.getDurationMin(), guests));
        i.setMeetingUrl(link.url()); i.setExternalId(link.externalId());
    }

    private void cancelExternal(Interview i, Long companyId, Long byUserId) {
        String code = PROVIDER.get(i.getMeetingMode());
        if (code == null || i.getExternalId() == null || i.getExternalId().isBlank()) return;
        try {
            ConnectorProvider p = connections.providerOf(code).orElse(null);
            if (!(p instanceof MeetingCapable maker)) return;
            Connection c = connections.companyConnection(companyId, code)
                    .or(() -> byUserId == null ? Optional.empty() : connections.connectionOf(companyId, byUserId, code)).orElse(null);
            if (c != null) maker.cancelMeeting(connections.tokenFor(c), i.getExternalId());
        } catch (RuntimeException e) {
            log.warn("Could not cancel the {} meeting {}: {}", code, i.getExternalId(), e.getMessage());   // the interview is cancelled here regardless
        }
    }

    // ------------------------------------------------------------------ scorecards

    @Transactional
    public InterviewFeedback submitFeedback(Long companyId, Long id, int empId, FeedbackInput in) {
        Interview i = interview(companyId, id);
        List<Integer> panelIds = panel.findByInterviewId(id).stream().map(InterviewPanelMember::getEmpId).toList();
        if (!panelIds.contains(empId)) throw new org.springframework.security.access.AccessDeniedException("You are not on this interview's panel.");
        if ("CANCELLED".equals(i.getStatus())) throw new IllegalArgumentException("This interview was cancelled.");
        if (in.rating() == null || in.rating() < 1 || in.rating() > 5) throw new IllegalArgumentException("Rate the candidate from 1 to 5.");
        String rec = in.recommendation() == null ? "" : in.recommendation().trim().toUpperCase();
        if (!RECOMMENDATIONS.contains(rec)) throw new IllegalArgumentException("Choose your recommendation.");
        InterviewFeedback f = feedback.findByInterviewIdAndEmpId(id, empId).orElseGet(() -> { InterviewFeedback n = new InterviewFeedback(); n.setInterviewId(id); n.setEmpId(empId); return n; });
        f.setRating(in.rating()); f.setRecommendation(rec);
        f.setStrengths(clip(in.strengths(), 1500, "Strengths")); f.setConcerns(clip(in.concerns(), 1500, "Concerns")); f.setNotes(clip(in.notes(), 3000, "Notes"));
        f.setSubmittedAt(LocalDateTime.now());
        feedback.save(f);
        if ("SCHEDULED".equals(i.getStatus()) && feedback.findByInterviewId(id).size() >= panelIds.size()) {
            i.setStatus("COMPLETED"); i.setUpdatedAt(LocalDateTime.now()); interviews.save(i);
            notifications.sendInAppOnly(companyId, List.of(i.getCreatedByEmpId()), "INTERVIEW", "All feedback is in for \"" + i.getRoundName() + "\". The interview report is ready.");
        }
        return f;
    }

    // ------------------------------------------------------------------ read

    /** HR sees every interview; anyone else sees only the ones they are on the panel of. */
    public List<Map<String, Object>> list(Long companyId, int empId, boolean agent, Long candidateId, String status, boolean upcomingOnly) {
        List<Interview> rows;
        if (agent) rows = candidateId != null ? interviews.findByCompanyIdAndCandidateIdOrderByStartsAtAsc(companyId, candidateId) : interviews.findByCompanyIdOrderByStartsAtDesc(companyId);
        else {
            Set<Long> mine = panel.findByEmpId(empId).stream().map(InterviewPanelMember::getInterviewId).collect(Collectors.toSet());
            rows = mine.isEmpty() ? List.of() : interviews.findByCompanyIdAndIdInOrderByStartsAtDesc(companyId, mine);
            if (candidateId != null) rows = rows.stream().filter(x -> candidateId.equals(x.getCandidateId())).toList();
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return views(companyId, rows.stream()
                .filter(x -> status == null || status.isBlank() || x.getStatus().equalsIgnoreCase(status))
                .filter(x -> !upcomingOnly || (x.getStartsAt().isAfter(now.minusHours(2)) && "SCHEDULED".equals(x.getStatus()))).toList(), empId, agent);
    }

    public Map<String, Object> get(Long companyId, Long id, int empId, boolean agent) {
        Interview i = interview(companyId, id);
        if (!agent && panel.findByInterviewId(id).stream().noneMatch(m -> m.getEmpId() == empId)) throw new org.springframework.security.access.AccessDeniedException("You are not on this interview's panel.");
        return views(companyId, List.of(i), empId, agent).get(0);
    }

    private List<Map<String, Object>> views(Long companyId, List<Interview> rows, int viewer, boolean agent) {
        if (rows.isEmpty()) return List.of();
        List<Long> ids = rows.stream().map(Interview::getId).toList();
        Map<Long, List<InterviewPanelMember>> panels = panel.findByInterviewIdIn(ids).stream().collect(Collectors.groupingBy(InterviewPanelMember::getInterviewId));
        Map<Long, List<InterviewFeedback>> fb = feedback.findByInterviewIdIn(ids).stream().collect(Collectors.groupingBy(InterviewFeedback::getInterviewId));
        Set<Integer> emps = panels.values().stream().flatMap(List::stream).map(InterviewPanelMember::getEmpId).collect(Collectors.toSet());
        Map<Integer, User> people = peopleOf(companyId, emps);
        Map<Long, Candidate> cands = candidates.findAllById(rows.stream().map(Interview::getCandidateId).collect(Collectors.toSet())).stream()
                .filter(c -> c.getCompanyId().equals(companyId)).collect(Collectors.toMap(Candidate::getId, c -> c));
        Map<Long, String> jobs = openings.findAllById(rows.stream().map(Interview::getOpeningId).collect(Collectors.toSet())).stream()
                .filter(o -> o.getCompanyId().equals(companyId)).collect(Collectors.toMap(JobOpening::getId, JobOpening::getTitle));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Interview i : rows) {
            Candidate c = cands.get(i.getCandidateId());
            List<InterviewPanelMember> ms = panels.getOrDefault(i.getId(), List.of());
            Set<Integer> done = fb.getOrDefault(i.getId(), List.of()).stream().map(InterviewFeedback::getEmpId).collect(Collectors.toSet());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", i.getId()); m.put("candidateId", i.getCandidateId());
            m.put("candidate", c == null ? "Deleted candidate" : c.getFullName());
            if (agent && c != null) m.put("candidateEmail", c.getEmail());
            m.put("opening", jobs.getOrDefault(i.getOpeningId(), "")); m.put("round", i.getRoundName());
            m.put("startsAt", i.getStartsAt().toInstant(ZoneOffset.UTC).toString()); m.put("durationMin", i.getDurationMin());
            m.put("mode", i.getMeetingMode()); m.put("meetingUrl", i.getMeetingUrl()); m.put("location", i.getLocation()); m.put("notes", i.getNotes());
            m.put("status", i.getStatus());
            m.put("panel", ms.stream().map(x -> {
                Map<String, Object> pm = new LinkedHashMap<>();
                pm.put("empId", x.getEmpId()); pm.put("name", people.containsKey(x.getEmpId()) ? people.get(x.getEmpId()).getName() : "Former employee");
                pm.put("submitted", done.contains(x.getEmpId()));
                return pm;
            }).toList());
            m.put("feedbackCount", done.size());
            m.put("onPanel", ms.stream().anyMatch(x -> x.getEmpId() == viewer));
            m.put("mySubmitted", done.contains(viewer));
            out.add(m);
        }
        return out;
    }

    /** One interview's scorecards in one view, plus a rule-based summary. Never exposes anything to non-HR callers. */
    public Map<String, Object> report(Long companyId, Long id) {
        Interview i = interview(companyId, id);
        Candidate c = candidates.findByIdAndCompanyId(i.getCandidateId(), companyId).orElse(null);
        List<Integer> expected = panel.findByInterviewId(id).stream().map(InterviewPanelMember::getEmpId).toList();
        List<InterviewFeedback> fbs = feedback.findByInterviewId(id);
        Map<Integer, User> people = peopleOf(companyId, expected);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("interview", views(companyId, List.of(i), -1, true).get(0));
        out.put("scorecards", scorecards(fbs, people));
        out.put("summary", summarise(fbs, expected.size()));
        out.put("pending", expected.stream().filter(e -> fbs.stream().noneMatch(f -> f.getEmpId().equals(e))).map(e -> people.containsKey(e) ? people.get(e).getName() : "Former employee").toList());
        out.put("text", text(c == null ? "Deleted candidate" : c.getFullName(), i, fbs, people, expected.size()));
        return out;
    }

    /** Every round for a candidate, with an overall summary across all scorecards. */
    public Map<String, Object> candidateReport(Long companyId, Long candidateId) {
        Candidate c = candidates.findByIdAndCompanyId(candidateId, companyId).orElseThrow(() -> new IllegalArgumentException("That candidate was not found."));
        List<Interview> rows = interviews.findByCompanyIdAndCandidateIdOrderByStartsAtAsc(companyId, candidateId).stream().filter(x -> !"CANCELLED".equals(x.getStatus())).toList();
        List<Map<String, Object>> rounds = new ArrayList<>();
        List<InterviewFeedback> all = new ArrayList<>(); int expected = 0;
        for (Interview i : rows) {
            Map<String, Object> r = report(companyId, i.getId());
            rounds.add(r);
            all.addAll(feedback.findByInterviewId(i.getId()));
            expected += panel.findByInterviewId(i.getId()).size();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("candidate", Map.of("id", c.getId(), "name", c.getFullName(), "stage", c.getStage()));
        out.put("rounds", rounds);
        out.put("overall", summarise(all, expected));
        return out;
    }

    private List<Map<String, Object>> scorecards(List<InterviewFeedback> fbs, Map<Integer, User> people) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (InterviewFeedback f : fbs) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("empId", f.getEmpId()); m.put("name", people.containsKey(f.getEmpId()) ? people.get(f.getEmpId()).getName() : "Former employee");
            m.put("rating", f.getRating()); m.put("recommendation", f.getRecommendation());
            m.put("strengths", f.getStrengths()); m.put("concerns", f.getConcerns()); m.put("notes", f.getNotes());
            m.put("submittedAt", f.getSubmittedAt().toString());
            out.add(m);
        }
        return out;
    }

    /** Average rating, recommendation counts and a plain verdict. SPLIT means the panel disagrees. */
    static Map<String, Object> summarise(List<InterviewFeedback> fbs, int expected) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("submitted", fbs.size()); s.put("expected", expected);
        Map<String, Integer> tally = new LinkedHashMap<>();
        for (String r : List.of("STRONG_YES", "YES", "NO", "STRONG_NO")) tally.put(r, 0);
        for (InterviewFeedback f : fbs) tally.merge(f.getRecommendation(), 1, Integer::sum);
        s.put("tally", tally);
        if (fbs.isEmpty()) { s.put("averageRating", null); s.put("verdict", "PENDING"); return s; }
        double avg = fbs.stream().mapToInt(InterviewFeedback::getRating).average().orElse(0);
        s.put("averageRating", Math.round(avg * 10) / 10.0);
        double score = fbs.stream().mapToInt(f -> REC_SCORE.get(f.getRecommendation())).average().orElse(0);
        boolean positive = tally.get("STRONG_YES") + tally.get("YES") > 0, negative = tally.get("STRONG_NO") + tally.get("NO") > 0;
        String verdict = score >= 1.0 ? "RECOMMEND_HIRE" : score >= 0 ? "LEAN_HIRE" : score >= -1.0 ? "LEAN_NO_HIRE" : "RECOMMEND_NO_HIRE";
        s.put("verdict", verdict);
        s.put("split", positive && negative);
        s.put("strengths", fbs.stream().map(InterviewFeedback::getStrengths).filter(x -> x != null && !x.isBlank()).toList());
        s.put("concerns", fbs.stream().map(InterviewFeedback::getConcerns).filter(x -> x != null && !x.isBlank()).toList());
        return s;
    }

    private String text(String candidate, Interview i, List<InterviewFeedback> fbs, Map<Integer, User> people, int expected) {
        Map<String, Object> sum = summarise(fbs, expected);
        StringBuilder b = new StringBuilder();
        b.append("Interview report: ").append(candidate).append(" - ").append(i.getRoundName()).append("\n");
        b.append("When: ").append(whenText(i.getStartsAt())).append(" (").append(i.getDurationMin()).append(" min), status ").append(i.getStatus()).append("\n");
        b.append("Scorecards: ").append(fbs.size()).append(" of ").append(expected).append("\n");
        b.append("Average rating: ").append(sum.get("averageRating") == null ? "-" : sum.get("averageRating") + " / 5").append("\n");
        b.append("Panel verdict: ").append(sum.get("verdict")).append(Boolean.TRUE.equals(sum.get("split")) ? " (the panel is split)" : "").append("\n\n");
        for (InterviewFeedback f : fbs) {
            b.append("- ").append(people.containsKey(f.getEmpId()) ? people.get(f.getEmpId()).getName() : "Former employee").append(": ")
                    .append(f.getRating()).append("/5, ").append(f.getRecommendation()).append("\n");
            if (f.getStrengths() != null && !f.getStrengths().isBlank()) b.append("    Strengths: ").append(f.getStrengths()).append("\n");
            if (f.getConcerns() != null && !f.getConcerns().isBlank()) b.append("    Concerns: ").append(f.getConcerns()).append("\n");
            if (f.getNotes() != null && !f.getNotes().isBlank()) b.append("    Notes: ").append(f.getNotes()).append("\n");
        }
        b.append("\nThis summary supports the decision; it does not make it.");
        return b.toString();
    }

    // ------------------------------------------------------------------ helpers

    private Interview interview(Long companyId, Long id) {
        return interviews.findByIdAndCompanyId(id == null ? -1L : id, companyId).orElseThrow(() -> new IllegalArgumentException("That interview was not found."));
    }

    /** Accepts an ISO-8601 time with an offset (2026-12-01T10:30:00+05:30) or a UTC "Z" time; stored as UTC. */
    private static LocalDateTime parseStart(String s) {
        if (s == null || s.isBlank()) throw new IllegalArgumentException("Pick a date and time.");
        try { return OffsetDateTime.parse(s.trim()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime(); }
        catch (DateTimeException e) { throw new IllegalArgumentException("That date and time is not valid."); }
    }

    private List<Integer> cleanPanel(Long companyId, List<Integer> ids) {
        List<Integer> clean = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) throw new IllegalArgumentException("Choose at least one interviewer.");
        if (clean.size() > 8) throw new IllegalArgumentException("A panel has at most 8 interviewers.");
        if (users.findAllByCompanyIdAndEmpIdIn(companyId, clean).size() != clean.size()) throw new IllegalArgumentException("One of the interviewers is not in your company.");
        return clean;
    }

    private Map<Integer, User> peopleOf(Long companyId, Collection<Integer> empIds) {
        if (empIds.isEmpty()) return Map.of();
        return users.findAllByCompanyIdAndEmpIdIn(companyId, empIds).stream().collect(Collectors.toMap(User::getEmpId, u -> u, (a, b) -> a, LinkedHashMap::new));
    }

    /** An interviewer cannot be in two scheduled interviews that overlap. */
    private void assertFree(Long companyId, List<Integer> empIds, LocalDateTime start, int minutes, Long ignoreId) {
        LocalDateTime end = start.plusMinutes(minutes);
        Map<Integer, User> people = peopleOf(companyId, empIds);
        for (Integer e : empIds) {
            Set<Long> ids = panel.findByEmpId(e).stream().map(InterviewPanelMember::getInterviewId).filter(x -> !x.equals(ignoreId)).collect(Collectors.toSet());
            if (ids.isEmpty()) continue;
            for (Interview o : interviews.findByCompanyIdAndIdInOrderByStartsAtDesc(companyId, ids)) {
                if (!"SCHEDULED".equals(o.getStatus())) continue;
                if (o.getStartsAt().isBefore(end) && o.getStartsAt().plusMinutes(o.getDurationMin()).isAfter(start)) {
                    throw new IllegalArgumentException((people.containsKey(e) ? people.get(e).getName() : "An interviewer") + " already has an interview at that time.");
                }
            }
        }
    }

    private static String clip(String s, int max, String what) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        if (t.length() > max) throw new IllegalArgumentException(what + " is too long (up to " + max + " characters).");
        return t;
    }

    private String whenText(LocalDateTime utc) {
        ZoneId zone;
        try { zone = ZoneId.of(displayZone); } catch (DateTimeException e) { zone = ZoneId.of("UTC"); }
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a z", Locale.ENGLISH));
    }

    private static String modeText(Interview i) {
        return switch (i.getMeetingMode()) {
            case "MEET" -> "Google Meet"; case "ZOOM" -> "Zoom"; case "TEAMS" -> "Microsoft Teams";
            case "ONSITE" -> "In person"; case "PHONE" -> "Phone call"; default -> "Online";
        };
    }

    /** In-app notices for the panel and an email to everyone (panel and candidate). Never throws. */
    private void announce(Interview i, Candidate cand, Map<Integer, User> people, String verb, String heading) {
        try {
            String when = whenText(i.getStartsAt());
            notifications.sendInAppOnly(i.getCompanyId(), new ArrayList<>(people.keySet()), "INTERVIEW",
                    heading + ": " + i.getRoundName() + " with " + cand.getFullName() + ", " + when + ".");
            List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{"Round", i.getRoundName()}); rows.add(new String[]{"When", when});
            rows.add(new String[]{"Length", i.getDurationMin() + " minutes"}); rows.add(new String[]{"Format", modeText(i)});
            if (i.getLocation() != null) rows.add(new String[]{"Where", i.getLocation()});
            String link = "cancelled".equals(verb) ? null : i.getMeetingUrl();
            String[][] facts = rows.toArray(new String[0][]);
            String subject = heading + ": " + i.getRoundName();
            String label = "Join the interview";
            email.sendInterviewEmail(cand.getEmail(), cand.getFullName(), subject, heading,
                    "Your interview for the " + i.getRoundName() + " round has been " + verb + ".", facts, link, label);
            for (User u : people.values()) {
                if (u.getEmail() == null) continue;
                email.sendInterviewEmail(u.getEmail(), u.getName(), subject, heading,
                        "The " + i.getRoundName() + " interview with " + cand.getFullName() + " has been " + verb + ". After it, please fill in your scorecard in Tenemsa.",
                        facts, "cancelled".equals(verb) ? null : frontendUrl.replaceAll("/+$", "") + "/user/interviews", "Open my interviews");
            }
        } catch (RuntimeException e) {
            log.warn("Could not send the interview notices: {}", e.toString());
        }
    }
}
