package com.tenemsa.platform.performance.service;

import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.performance.model.PeerFeedback;
import com.tenemsa.platform.performance.repository.PeerFeedbackRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Praise and suggestions between colleagues. The receiver reads them; an anonymous one hides who wrote it from everyone, including admins. */
@Service
public class PeerFeedbackService {

    public static final int PER_DAY = 20;

    private final PeerFeedbackRepository repo;
    private final PeopleLookup people;
    private final NotificationService notifications;

    public PeerFeedbackService(PeerFeedbackRepository repo, PeopleLookup people, NotificationService notifications) { this.repo = repo; this.people = people; this.notifications = notifications; }

    @Transactional
    public PeerFeedback give(Long companyId, int me, Integer to, String kind, String message, boolean anonymous) {
        if (to == null || to == me) throw new IllegalArgumentException("Choose a colleague other than yourself.");
        if (!people.exists(companyId, to)) throw new IllegalArgumentException("That person is not in your company.");
        String k = kind == null ? "" : kind.toUpperCase();
        if (!k.equals("PRAISE") && !k.equals("SUGGESTION")) throw new IllegalArgumentException("Choose praise or a suggestion.");
        String m = message == null ? "" : message.trim();
        if (m.length() < 5 || m.length() > 1000) throw new IllegalArgumentException("Write 5 to 1000 characters.");
        if (repo.countByCompanyIdAndFromEmpIdAndCreatedAtAfter(companyId, me, LocalDateTime.now().minusDays(1)) >= PER_DAY) throw new IllegalArgumentException("You have sent a lot of feedback today. Try again tomorrow.");
        PeerFeedback f = new PeerFeedback();
        f.setCompanyId(companyId); f.setFromEmpId(me); f.setToEmpId(to); f.setKind(k); f.setMessage(m); f.setAnonymous(anonymous);
        f = repo.save(f);
        try { notifications.sendInAppOnly(companyId, List.of(to), "PEER_FEEDBACK", "PRAISE".equals(k) ? "A colleague sent you praise." : "A colleague sent you a suggestion."); } catch (RuntimeException ignored) { /* best effort */ }
        return f;
    }

    private List<Map<String, Object>> rows(Long companyId, List<PeerFeedback> list, boolean hideAuthor) {
        Set<Integer> ids = new HashSet<>();
        list.forEach(f -> { ids.add(f.getToEmpId()); ids.add(f.getFromEmpId()); });
        Map<Integer, String> names = people.names(companyId, ids);
        return list.stream().map(f -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", f.getId()); m.put("kind", f.getKind()); m.put("message", f.getMessage()); m.put("anonymous", f.isAnonymous()); m.put("at", f.getCreatedAt().toString());
            m.put("from", f.isAnonymous() && hideAuthor ? "Someone" : names.getOrDefault(f.getFromEmpId(), "Former member"));
            m.put("to", names.getOrDefault(f.getToEmpId(), "Former member")); m.put("toEmpId", f.getToEmpId());
            return m;
        }).toList();
    }

    public List<Map<String, Object>> received(Long companyId, int me) { return rows(companyId, repo.findTop100ByCompanyIdAndToEmpIdOrderByIdDesc(companyId, me), true); }
    public List<Map<String, Object>> given(Long companyId, int me) { return rows(companyId, repo.findTop100ByCompanyIdAndFromEmpIdOrderByIdDesc(companyId, me), false); }

    /** What a manager's direct reports received. Anonymous authors stay hidden. */
    public List<Map<String, Object>> forTeam(Long companyId, int me) {
        Set<Integer> reports = people.directReports(companyId, me);
        List<PeerFeedback> all = new ArrayList<>();
        for (Integer r : reports) all.addAll(repo.findTop100ByCompanyIdAndToEmpIdOrderByIdDesc(companyId, r));
        all.sort((a, b) -> Long.compare(b.getId(), a.getId()));
        return rows(companyId, all.stream().limit(100).collect(Collectors.toList()), true);
    }
}
