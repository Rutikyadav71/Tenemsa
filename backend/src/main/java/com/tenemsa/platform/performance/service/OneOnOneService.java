package com.tenemsa.platform.performance.service;

import com.tenemsa.platform.performance.model.OneOnOne;
import com.tenemsa.platform.performance.model.OneOnOneItem;
import com.tenemsa.platform.performance.repository.OneOnOneItemRepository;
import com.tenemsa.platform.performance.repository.OneOnOneRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** One-to-one meetings between a manager and a direct report: shared agenda and action items, and private notes for the two of them. */
@Service
public class OneOnOneService {

    private final OneOnOneRepository meetings;
    private final OneOnOneItemRepository items;
    private final PeopleLookup people;

    public OneOnOneService(OneOnOneRepository meetings, OneOnOneItemRepository items, PeopleLookup people) { this.meetings = meetings; this.items = items; this.people = people; }

    private OneOnOne load(Long companyId, Long id, int me) {
        OneOnOne m = meetings.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That meeting no longer exists."));
        if (m.getManagerEmpId() != me && m.getReportEmpId() != me) throw new AccessDeniedException("This meeting is private to the two people in it.");
        return m;
    }

    @Transactional
    public OneOnOne schedule(Long companyId, int me, Integer withEmp, String date) {
        if (withEmp == null || withEmp == me) throw new IllegalArgumentException("Choose the other person.");
        if (!people.exists(companyId, withEmp)) throw new IllegalArgumentException("That person is not in your company.");
        LocalDate d;
        try { d = LocalDate.parse(date); } catch (Exception e) { throw new IllegalArgumentException("Choose the meeting date."); }
        if (d.isBefore(LocalDate.now().minusDays(30)) || d.isAfter(LocalDate.now().plusDays(365))) throw new IllegalArgumentException("Choose a date within the last 30 days or the next year.");
        OneOnOne m = new OneOnOne();
        m.setCompanyId(companyId); m.setMeetingDate(d);
        if (people.isManagerOf(companyId, me, withEmp)) { m.setManagerEmpId(me); m.setReportEmpId(withEmp); }
        else if (people.isManagerOf(companyId, withEmp, me)) { m.setManagerEmpId(withEmp); m.setReportEmpId(me); }
        else throw new IllegalArgumentException("One-to-ones are between a manager and their direct report. Set who reports to whom on the profile first.");
        return meetings.save(m);
    }

    @Transactional
    public OneOnOne saveNotes(Long companyId, Long id, int me, String notes) {
        OneOnOne m = load(companyId, id, me);
        String n = notes == null ? "" : notes.trim();
        if (n.length() > 2000) throw new IllegalArgumentException("Keep the notes under 2000 characters.");
        m.setNotes(n.isEmpty() ? null : n);
        return meetings.save(m);
    }

    @Transactional
    public OneOnOneItem addItem(Long companyId, Long meetingId, int me, String kind, String body) {
        OneOnOne m = load(companyId, meetingId, me);
        String k = kind == null ? "AGENDA" : kind.toUpperCase();
        if (!k.equals("AGENDA") && !k.equals("ACTION")) throw new IllegalArgumentException("Choose agenda or action.");
        String b = body == null ? "" : body.trim();
        if (b.length() < 2 || b.length() > 300) throw new IllegalArgumentException("Write 2 to 300 characters.");
        OneOnOneItem i = new OneOnOneItem();
        i.setMeetingId(m.getId()); i.setCompanyId(companyId); i.setKind(k); i.setBody(b); i.setAddedByEmpId(me);
        return items.save(i);
    }

    @Transactional
    public OneOnOneItem setDone(Long companyId, Long itemId, int me, boolean done) {
        OneOnOneItem i = items.findByIdAndCompanyId(itemId, companyId).orElseThrow(() -> new IllegalArgumentException("That item no longer exists."));
        load(companyId, i.getMeetingId(), me);
        i.setDone(done);
        return items.save(i);
    }

    @Transactional
    public void deleteItem(Long companyId, Long itemId, int me) {
        OneOnOneItem i = items.findByIdAndCompanyId(itemId, companyId).orElseThrow(() -> new IllegalArgumentException("That item no longer exists."));
        load(companyId, i.getMeetingId(), me);
        items.delete(i);
    }

    public List<Map<String, Object>> mine(Long companyId, int me) {
        List<OneOnOne> list = meetings.findTop100ByCompanyIdAndManagerEmpIdOrCompanyIdAndReportEmpIdOrderByMeetingDateDescIdDesc(companyId, me, companyId, me);
        if (list.isEmpty()) return List.of();
        Map<Long, List<OneOnOneItem>> byMeeting = items.findByCompanyIdAndMeetingIdInOrderByIdAsc(companyId, list.stream().map(OneOnOne::getId).toList()).stream().collect(Collectors.groupingBy(OneOnOneItem::getMeetingId));
        Set<Integer> ids = new HashSet<>();
        list.forEach(m -> { ids.add(m.getManagerEmpId()); ids.add(m.getReportEmpId()); });
        Map<Integer, String> names = people.names(companyId, ids);
        List<Map<String, Object>> out = new ArrayList<>();
        for (OneOnOne m : list) {
            int other = m.getManagerEmpId() == me ? m.getReportEmpId() : m.getManagerEmpId();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", m.getId()); r.put("date", m.getMeetingDate().toString()); r.put("withEmpId", other); r.put("with", names.getOrDefault(other, "Former member"));
            r.put("iAmManager", m.getManagerEmpId() == me); r.put("notes", m.getNotes());
            r.put("items", byMeeting.getOrDefault(m.getId(), List.of()).stream().map(i -> {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("id", i.getId()); x.put("kind", i.getKind()); x.put("body", i.getBody()); x.put("done", i.isDone()); x.put("by", names.getOrDefault(i.getAddedByEmpId(), "Someone")); return x;
            }).toList());
            out.add(r);
        }
        return out;
    }
}
