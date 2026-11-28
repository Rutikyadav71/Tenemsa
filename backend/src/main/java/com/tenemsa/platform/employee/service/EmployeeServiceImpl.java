package com.tenemsa.platform.employee.service;

import com.tenemsa.platform.company.model.Company;
import com.tenemsa.platform.company.repository.CompanyRepository;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.mail.EmailService;
import com.tenemsa.platform.notification.model.Notification;
import com.tenemsa.platform.notification.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Implements employee operations, always scoped by company id.
 * Deleting an employee first removes their refresh and verification tokens and profile and clears the manager link of anyone who reported to them, otherwise the database refuses the delete.
 */
@Service
public class EmployeeServiceImpl implements EmployeeService {

    @Autowired private UserRepository repo;
    @Autowired private CompanyRepository companyRepo;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationRepository notificationRepo;
    // Was a private sendWelcomeEmail() built directly on JavaMailSender here,
    // duplicating what a separate (unused) EmailService.java already
    // attempted elsewhere. Consolidated into one real, shared EmailService —
    // see that class for why, and for the other emails it now sends
    // (verification, password reset) that this class has no reason to know about.
    @Autowired private EmailService emailService;
    @Autowired private com.tenemsa.platform.company.service.CompanyLimits limits;
    @Autowired private com.tenemsa.platform.connections.service.ConnectionService connectionService;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** Sign-in and verification tokens point at the user, so they must go first or the delete is refused by the database. */
    private void removeTokens(Long companyId, int empId) {
        for (String table : new String[]{"refresh_tokens", "verification_tokens"}) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id IN (SELECT id FROM users WHERE company_id = ? AND emp_id = ?)", companyId, empId);
        }
        // Their profile goes too, and anyone who reported to them is left with no manager set.
        jdbc.update("UPDATE user_profiles SET reports_to_user_id = NULL WHERE reports_to_user_id IN (SELECT id FROM users WHERE company_id = ? AND emp_id = ?)", companyId, empId);
        jdbc.update("DELETE FROM user_profiles WHERE user_id IN (SELECT id FROM users WHERE company_id = ? AND emp_id = ?)", companyId, empId);
    }

    @Override
    public Page<User> getAll(Long companyId, Pageable pageable) {
        return repo.findAllByCompanyId(companyId, pageable);
    }

    @Override
    public List<User> getByEmpIds(Long companyId, java.util.Collection<Integer> empIds) {
        return repo.findAllByCompanyIdAndEmpIdIn(companyId, empIds);
    }

    @Override
    public User getById(Long companyId, int empId) {
        return repo.findByCompanyIdAndEmpId(companyId, empId).orElse(null);
    }

    @Override
    public User create(Long companyId, User user) {
        Company company = companyRepo.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        user.setCompany(company);
        limits.assertCanAddUser(companyId);

        // Employee numbers are per company: use the one asked for if it is free,
        // otherwise (or when none was given) the next free number.
        if (user.getEmpId() == null) {
            user.setEmpId(repo.nextEmpId(companyId));
        } else if (repo.existsByCompanyIdAndEmpId(companyId, user.getEmpId())) {
            throw new RuntimeException("Employee ID " + user.getEmpId() + " is already used in your company.");
        }

        if (repo.existsByEmailAndCompanyId(user.getEmail(), companyId)) {
            throw new RuntimeException("An employee with this email already exists in your company.");
        }

        String plainPassword = user.getPassword();
        user.setPassword(passwordEncoder.encode(plainPassword));

        User saved = repo.save(user);
        Notification notif = new Notification("Employee added: " + saved.getName());
        notif.setCompanyId(companyId);
        notificationRepo.save(notif);

        return saved;
    }

    @Override
    public User update(Long companyId, int empId, User user) {
        User existing = repo.findByCompanyIdAndEmpId(companyId, empId).orElse(null);
        if (existing == null) return null;

        existing.setName(user.getName());
        existing.setDepartment(user.getDepartment());
        if (user.getEmail() != null && !user.getEmail().equalsIgnoreCase(existing.getEmail())
                && repo.existsByEmailAndCompanyId(user.getEmail(), companyId)) {
            throw new RuntimeException("Another employee in your company already uses this email.");
        }
        existing.setEmail(user.getEmail());
        existing.setSalary(user.getSalary());

        if (user.getPassword() != null && !user.getPassword().isEmpty()) {
            existing.setPassword(passwordEncoder.encode(user.getPassword()));
        }

        return repo.save(existing);
    }

    @Override
    @Transactional
    public void delete(Long companyId, int empId) {
        User user = repo.findByCompanyIdAndEmpId(companyId, empId).orElse(null);
        if (user != null) {
            removeTokens(companyId, empId);
            connectionService.removeAllForUser(companyId, user.getId());   // their app sign-ins must not outlive them
            repo.delete(user);
        } else {
            System.out.println("Employee not found with empId: " + empId + " in company " + companyId);
        }
    }

    @Override
    public List<User> searchEmployees(Long companyId, String keyword) {
        return repo.searchUsersInCompany(companyId, keyword);
    }

    @Override
    @Transactional
    public void deleteMultiple(Long companyId, List<Integer> empIds) {
        for (Integer id : empIds) if (id != null) removeTokens(companyId, id);
        repo.deleteAllByCompanyIdAndEmpIdIn(companyId, empIds);
    }
}
