package com.tenemsa.platform.helpdesk.service;

import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.helpdesk.model.Asset;
import com.tenemsa.platform.helpdesk.model.AssetHistory;
import com.tenemsa.platform.helpdesk.repository.AssetHistoryRepository;
import com.tenemsa.platform.helpdesk.repository.AssetRepository;
import com.tenemsa.platform.notification.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** The company asset register: who has which laptop, phone or chair, its warranty, and a history of every hand-over. */
@Service
public class AssetService {

    public static final Set<String> CATEGORIES = Set.of("LAPTOP", "DESKTOP", "PHONE", "MONITOR", "ACCESSORY", "FURNITURE", "SOFTWARE", "OTHER");
    public static final Set<String> STATUSES = Set.of("AVAILABLE", "ASSIGNED", "IN_REPAIR", "RETIRED");

    public record AssetInput(String tag, String name, String category, String serialNumber, String purchaseDate, String warrantyUntil, String notes) {}

    private final AssetRepository assets;
    private final AssetHistoryRepository history;
    private final UserRepository users;
    private final NotificationService notifications;

    public AssetService(AssetRepository assets, AssetHistoryRepository history, UserRepository users, NotificationService notifications) {
        this.assets = assets; this.history = history; this.users = users; this.notifications = notifications;
    }

    private static String text(String s, int min, int max, String what) {
        String t = s == null ? "" : s.trim().replaceAll("[ \\t]+", " ");
        if (t.length() < min || t.length() > max) throw new IllegalArgumentException(what + " needs " + min + " to " + max + " characters.");
        return t;
    }
    private static LocalDate date(String s, String what) {
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception e) { throw new IllegalArgumentException("Choose a valid " + what + "."); }
    }

    private void log(Long companyId, Long assetId, String action, Integer emp, int by, String note) {
        AssetHistory h = new AssetHistory();
        h.setAssetId(assetId); h.setCompanyId(companyId); h.setAction(action); h.setEmpId(emp); h.setByEmpId(by);
        String n = note == null ? "" : note.trim(); h.setNote(n.isEmpty() ? null : (n.length() > 200 ? n.substring(0, 200) : n));
        history.save(h);
    }

    private Asset load(Long companyId, Long id) { return assets.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new IllegalArgumentException("That asset no longer exists.")); }

    private void fill(Asset a, AssetInput in) {
        if (in.name() != null) a.setName(text(in.name(), 2, 120, "The name"));
        if (in.category() != null) { String c = in.category().toUpperCase(); if (!CATEGORIES.contains(c)) throw new IllegalArgumentException("Choose a category."); a.setCategory(c); }
        if (in.serialNumber() != null) { String s = in.serialNumber().trim(); if (s.length() > 80) throw new IllegalArgumentException("Keep the serial number under 80 characters."); a.setSerialNumber(s.isEmpty() ? null : s); }
        if (in.purchaseDate() != null) a.setPurchaseDate(date(in.purchaseDate(), "purchase date"));
        if (in.warrantyUntil() != null) a.setWarrantyUntil(date(in.warrantyUntil(), "warranty date"));
        if (a.getPurchaseDate() != null && a.getWarrantyUntil() != null && a.getWarrantyUntil().isBefore(a.getPurchaseDate())) throw new IllegalArgumentException("The warranty can't end before the purchase date.");
        if (in.notes() != null) { String n = in.notes().trim(); if (n.length() > 500) throw new IllegalArgumentException("Keep the notes under 500 characters."); a.setNotes(n.isEmpty() ? null : n); }
    }

    @Transactional
    public Asset create(Long companyId, int by, AssetInput in) {
        String tag = text(in.tag(), 2, 40, "The asset tag").replace(' ', '-').toUpperCase();
        if (assets.existsByCompanyIdAndTagIgnoreCase(companyId, tag)) throw new IllegalArgumentException("There is already an asset tagged " + tag + ".");
        Asset a = new Asset();
        a.setCompanyId(companyId); a.setTag(tag); a.setStatus("AVAILABLE");
        if (in.name() == null || in.category() == null) throw new IllegalArgumentException("Give the asset a name and a category.");
        fill(a, in);
        a = assets.save(a);
        log(companyId, a.getId(), "CREATED", null, by, null);
        return a;
    }

    @Transactional
    public Asset update(Long companyId, Long id, AssetInput in) { Asset a = load(companyId, id); fill(a, in); return assets.save(a); }

    @Transactional
    public Asset assign(Long companyId, Long id, int by, Integer empId, String note) {
        Asset a = load(companyId, id);
        if (!"AVAILABLE".equals(a.getStatus())) throw new IllegalArgumentException(a.getTag() + " is " + a.getStatus().toLowerCase().replace('_', ' ') + " and can't be handed out.");
        if (empId == null) throw new IllegalArgumentException("Choose the person.");
        User u = users.findByCompanyIdAndEmpId(companyId, empId).orElseThrow(() -> new IllegalArgumentException("That person is not in your company."));
        if (u.isFrozen()) throw new IllegalArgumentException(u.getName() + " is no longer active.");
        a.setStatus("ASSIGNED"); a.setAssignedEmpId(empId); a.setAssignedAt(LocalDateTime.now());
        assets.save(a);
        log(companyId, id, "ASSIGNED", empId, by, note);
        try { notifications.sendInAppOnly(companyId, List.of(empId), "ASSET", a.getName() + " (" + a.getTag() + ") has been assigned to you."); } catch (RuntimeException ignored) { /* best effort */ }
        return a;
    }

    @Transactional
    public Asset returnAsset(Long companyId, Long id, int by, String note) {
        Asset a = load(companyId, id);
        if (!"ASSIGNED".equals(a.getStatus())) throw new IllegalArgumentException(a.getTag() + " is not assigned to anyone.");
        Integer holder = a.getAssignedEmpId();
        a.setStatus("AVAILABLE"); a.setAssignedEmpId(null); a.setAssignedAt(null);
        assets.save(a);
        log(companyId, id, "RETURNED", holder, by, note);
        return a;
    }

    @Transactional
    public Asset setStatus(Long companyId, Long id, int by, String status, String note) {
        Asset a = load(companyId, id);
        String s = status == null ? "" : status.toUpperCase();
        if (!List.of("AVAILABLE", "IN_REPAIR", "RETIRED").contains(s)) throw new IllegalArgumentException("Choose available, in repair or retired.");
        if ("ASSIGNED".equals(a.getStatus())) throw new IllegalArgumentException("Return " + a.getTag() + " first.");
        a.setStatus(s);
        assets.save(a);
        log(companyId, id, "STATUS", null, by, s.toLowerCase().replace('_', ' ') + (note == null || note.isBlank() ? "" : ": " + note.trim()));
        return a;
    }

    // ---- views ----
    private List<Map<String, Object>> rows(Long companyId, List<Asset> list) {
        Map<Integer, User> who = users.findAllByCompanyId(companyId).stream().filter(u -> u.getEmpId() != null).collect(Collectors.toMap(User::getEmpId, u -> u, (x, y) -> x));
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Asset a : list) {
            User h = a.getAssignedEmpId() == null ? null : who.get(a.getAssignedEmpId());
            Long left = a.getWarrantyUntil() == null ? null : ChronoUnit.DAYS.between(today, a.getWarrantyUntil());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId()); m.put("tag", a.getTag()); m.put("name", a.getName()); m.put("category", a.getCategory()); m.put("serialNumber", a.getSerialNumber());
            m.put("purchaseDate", a.getPurchaseDate() == null ? null : a.getPurchaseDate().toString()); m.put("warrantyUntil", a.getWarrantyUntil() == null ? null : a.getWarrantyUntil().toString());
            m.put("warrantyDaysLeft", left); m.put("warrantySoon", left != null && left >= 0 && left <= 30 && !"RETIRED".equals(a.getStatus())); m.put("warrantyExpired", left != null && left < 0);
            m.put("status", a.getStatus()); m.put("notes", a.getNotes());
            m.put("holderEmpId", a.getAssignedEmpId()); m.put("holder", a.getAssignedEmpId() == null ? null : (h == null ? "Former member" : h.getName()));
            m.put("holderInactive", a.getAssignedEmpId() != null && (h == null || h.isFrozen())); m.put("assignedAt", a.getAssignedAt() == null ? null : a.getAssignedAt().toString());
            out.add(m);
        }
        return out;
    }

    public List<Map<String, Object>> list(Long companyId, String status, String q) {
        String needle = q == null ? "" : q.trim().toLowerCase();
        List<Asset> list = assets.findByCompanyIdOrderByIdDesc(companyId).stream().filter(a -> status == null || status.isBlank() || status.equalsIgnoreCase(a.getStatus()))
                .filter(a -> needle.isEmpty() || a.getTag().toLowerCase().contains(needle) || a.getName().toLowerCase().contains(needle) || (a.getSerialNumber() != null && a.getSerialNumber().toLowerCase().contains(needle))).limit(500).toList();
        return rows(companyId, list);
    }

    public List<Map<String, Object>> mine(Long companyId, int me) { return rows(companyId, assets.findByCompanyIdAndAssignedEmpIdOrderByIdDesc(companyId, me)); }

    public List<Map<String, Object>> historyOf(Long companyId, Long id) {
        load(companyId, id);
        List<AssetHistory> hs = history.findTop50ByCompanyIdAndAssetIdOrderByIdDesc(companyId, id);
        Set<Integer> ids = new HashSet<>();
        hs.forEach(h -> { ids.add(h.getByEmpId()); if (h.getEmpId() != null) ids.add(h.getEmpId()); });
        Map<Integer, String> names = users.findAllByCompanyIdAndEmpIdIn(companyId, ids).stream().collect(Collectors.toMap(User::getEmpId, User::getName, (x, y) -> x));
        return hs.stream().map(h -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.getId()); m.put("action", h.getAction()); m.put("person", h.getEmpId() == null ? null : names.getOrDefault(h.getEmpId(), "Former member"));
            m.put("by", names.getOrDefault(h.getByEmpId(), "Someone")); m.put("note", h.getNote()); m.put("at", h.getCreatedAt().toString());
            return m;
        }).toList();
    }

    public Map<String, Object> summary(Long companyId) {
        List<Map<String, Object>> all = rows(companyId, assets.findByCompanyIdOrderByIdDesc(companyId));
        Map<String, Object> m = new LinkedHashMap<>();
        for (String s : List.of("AVAILABLE", "ASSIGNED", "IN_REPAIR", "RETIRED")) m.put(s, all.stream().filter(a -> s.equals(a.get("status"))).count());
        m.put("warrantySoon", all.stream().filter(a -> Boolean.TRUE.equals(a.get("warrantySoon"))).count());
        m.put("holderInactive", all.stream().filter(a -> Boolean.TRUE.equals(a.get("holderInactive"))).count());
        return m;
    }
}
