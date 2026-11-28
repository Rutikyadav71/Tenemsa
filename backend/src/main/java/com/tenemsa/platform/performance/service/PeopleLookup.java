package com.tenemsa.platform.performance.service;

import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.profile.model.UserProfile;
import com.tenemsa.platform.profile.repository.UserProfileRepository;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/** Names and reporting lines by employee ID, always inside one company. A manager is whoever the person's profile says they report to. */
@Component
public class PeopleLookup {

    private final UserRepository users;
    private final UserProfileRepository profiles;

    public PeopleLookup(UserRepository users, UserProfileRepository profiles) { this.users = users; this.profiles = profiles; }

    public Map<Integer, String> names(Long companyId, Collection<Integer> empIds) {
        if (empIds.isEmpty()) return Map.of();
        return users.findAllByCompanyIdAndEmpIdIn(companyId, empIds).stream().collect(Collectors.toMap(User::getEmpId, User::getName, (a, b) -> a));
    }

    public boolean exists(Long companyId, Integer empId) { return empId != null && users.existsByCompanyIdAndEmpId(companyId, empId); }

    /** empId -> manager's empId, for everyone who has a manager set. */
    public Map<Integer, Integer> managers(Long companyId) {
        Map<Long, Integer> empOfUser = new HashMap<>();
        List<User> all = users.findAllByCompanyId(companyId);
        for (User u : all) if (u.getEmpId() != null) empOfUser.put(u.getId(), u.getEmpId());
        Map<Long, UserProfile> byUser = profiles.findAllByCompanyId(companyId).stream().collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));
        Map<Integer, Integer> out = new HashMap<>();
        for (User u : all) {
            UserProfile p = byUser.get(u.getId());
            Integer mgr = p == null || p.getReportsToUserId() == null ? null : empOfUser.get(p.getReportsToUserId());
            if (u.getEmpId() != null && mgr != null && !mgr.equals(u.getEmpId())) out.put(u.getEmpId(), mgr);
        }
        return out;
    }

    public Integer managerOf(Long companyId, Integer empId) { return managers(companyId).get(empId); }

    public boolean isManagerOf(Long companyId, Integer managerEmpId, Integer empId) { return managerEmpId != null && managerEmpId.equals(managerOf(companyId, empId)); }

    public Set<Integer> directReports(Long companyId, Integer managerEmpId) {
        return managers(companyId).entrySet().stream().filter(e -> e.getValue().equals(managerEmpId)).map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    public List<Integer> activeEmpIds(Long companyId) {
        return users.findAllByCompanyId(companyId).stream().filter(u -> !u.isFrozen() && u.getEmpId() != null).map(User::getEmpId).toList();
    }
}
