package com.tenemsa.platform.auth.service;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.auth.dto.AuthResponse;
import com.tenemsa.platform.auth.dto.LoginRequest;
import com.tenemsa.platform.auth.model.VerificationToken;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.mail.EmailService;
import com.tenemsa.platform.security.JwtUtil;
import com.tenemsa.platform.security.PasswordPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Previously had two near-identical methods (adminLogin, employeeLogin) doing
 * the same email+password check against two different tables. Now there's
 * one table, so there's one login method — the two controllers that call in
 * (AuthController for general login, AdminController for the admin panel)
 * each apply their own role check afterward, since "is this an admin login"
 * is a caller concern, not an authentication concern.
 */
@Service
public class AuthService {

    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TokenService tokenService;
    @Autowired private EmailService emailService;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private AuditService auditService;
    @Autowired private com.tenemsa.platform.company.service.CompanyAccessGuard companyGuard;
    @Autowired private LoginThrottle loginThrottle;
    @Autowired private com.tenemsa.platform.security.AccessTokenRevocations accessRevocations;

    private void revokeAccess(User u) { accessRevocations.revokeAllFor(u.getCompany().getId(), u.getEmail()); }

    // RBAC phase 3: ADMIN added as its own role (was previously conflated
    // with OWNER) — without it here, a newly created Admin account would be
    // rejected by adminLogin() despite genuinely being an admin-tier account.
    private static final List<Role> ADMIN_EQUIVALENT_ROLES = List.of(Role.OWNER, Role.ADMIN, Role.SUPER_ADMIN, Role.HR);

    // Builds the full login/refresh response: short-lived JWT access token +
    // long-lived opaque refresh token + every profile field the frontend
    // needs. Previously this construction was duplicated almost verbatim in
    // both AuthController and AdminController; centralizing it here means a
    // field added once (like companyName below) reaches both login paths
    // automatically instead of needing two edits that can drift apart.
    private static java.util.List<String> permissionKeys(User user) {
        return com.tenemsa.platform.security.rbac.RolePermissionRegistry.permissionsFor(user.getRole())
                .stream().map(com.tenemsa.platform.security.rbac.Permission::getKey).sorted().toList();
    }

    public AuthResponse issueAuthResponse(User user, boolean rememberMe, String deviceLabel) {
        String accessToken = jwtUtil.generateToken(user.getEmail(), user.getRole(), user.getCompany().getId());
        String refreshToken = tokenService.issueRefreshToken(user, deviceLabel, rememberMe);

        AuthResponse resp = new AuthResponse(accessToken, user.getRole().name(), user.getName(), user.getEmail());
        resp.setRefreshToken(refreshToken);
        resp.setId(user.getId());
        resp.setEmpId(user.getEmpId());
        resp.setCompanyId(user.getCompany().getId());
        resp.setCompanyName(user.getCompany().getName());
        resp.setCompanySlug(user.getCompany().getSlug());
        resp.setDepartment(user.getDepartment());
        resp.setSalary(user.getSalary());
        resp.setPrimaryOwner(user.isPrimaryOwner());
        resp.setEmailVerified(user.isEmailVerified());
        resp.setPermissions(permissionKeys(user));
        return resp;
    }

    /** Runs the same checks as sign-in does after the password: workspace active, account not frozen. */
    public void assertCanSignIn(User user) {
        companyGuard.assertActive(user.getCompany().getId());
        if (user.isFrozen()) {
            throw new RuntimeException("ACCOUNT_FROZEN: Your account has been frozen. Contact your administrator.");
        }
    }

    /** Throws when the user's company is frozen or closed by the platform (used by Google sign-in too). */
    public void assertWorkspaceActive(User user) {
        companyGuard.assertActive(user.getCompany().getId());
    }

    public User login(LoginRequest request) {
        return login(request, "");
    }

    /** Password check with lockout: repeated wrong passwords for one email lock sign-in for a while (see LoginThrottle). */
    public User login(LoginRequest request, String ip) {
        String lockKey = request.getEmail() == null ? "" : request.getEmail().trim();
        loginThrottle.assertOpen(lockKey, ip);
        try {
            User user = checkPassword(request);
            loginThrottle.recordSuccess(lockKey, ip);
            return user;
        } catch (TooManyAttemptsException e) {
            throw e;
        } catch (RuntimeException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            // A frozen or suspended account has the right password; only wrong credentials count towards the lock.
            if (!msg.startsWith("ACCOUNT_FROZEN") && !msg.contains("WORKSPACE_SUSPENDED")) loginThrottle.recordFailure(lockKey, ip);
            throw e;
        }
    }

    private User checkPassword(LoginRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        String workspace = request.getWorkspace() == null ? "" : request.getWorkspace().trim();

        // Phase 4c: the same email may exist in several workspaces, so the
        // candidate set is every account with that email, narrowed to the
        // chosen workspace when there is one.
        List<User> candidates = userRepository.findAllByEmail(email).stream()
                .filter(u -> workspace.isEmpty() || workspace.equalsIgnoreCase(u.getCompany().getSlug()))
                .toList();
        if (candidates.isEmpty()) {
            throw new RuntimeException(workspace.isEmpty() ? "Invalid credentials" : "Invalid credentials for this workspace.");
        }

        // Accounts created via Google OAuth2 have no password. Only say so when
        // that is the single candidate, so a mixed set cannot be probed.
        List<User> passwordMatches = candidates.stream()
                .filter(u -> u.getAuthProvider() != User.AuthProvider.GOOGLE && u.getPassword() != null)
                .filter(u -> passwordEncoder.matches(request.getPassword(), u.getPassword()))
                .toList();
        if (passwordMatches.isEmpty()) {
            if (candidates.size() == 1 && (candidates.get(0).getAuthProvider() == User.AuthProvider.GOOGLE
                    || candidates.get(0).getPassword() == null)) {
                throw new RuntimeException("This account signs in with Google. Use \"Continue with Google\" instead.");
            }
            if (candidates.size() == 1) {
                User only = candidates.get(0);
                auditService.record(only.getCompany().getId(), only.getId(), only.getName(),
                        AuditAction.LOGIN_FAILED, "USER", String.valueOf(only.getId()), "Wrong password");
            }
            throw new RuntimeException(workspace.isEmpty() ? "Invalid credentials" : "Invalid credentials for this workspace.");
        }
        // The password proves the caller owns more than one account with this
        // email, so it is safe to tell them to pick a workspace.
        if (passwordMatches.size() > 1) {
            throw new RuntimeException("This email belongs to more than one workspace. Choose your workspace first.");
        }
        User user = passwordMatches.get(0);

        companyGuard.assertActive(user.getCompany().getId());
        if (user.isFrozen()) {
            throw new RuntimeException("ACCOUNT_FROZEN: Your account has been frozen. Contact your administrator.");
        }

        return user;
    }

    // Same as login(), but additionally requires an admin-equivalent role.
    // AdminController needs this because /api/admin/login used to be
    // implicitly admin-only by virtue of querying the separate Admin table —
    // now that both admins and employees live in the same table, that
    // implicit boundary has to become an explicit check here instead, or any
    // employee could authenticate through the admin endpoint.
    public User adminLogin(LoginRequest request) {
        return adminLogin(request, "");
    }

    public User adminLogin(LoginRequest request, String ip) {
        User user = login(request, ip);
        if (!ADMIN_EQUIVALENT_ROLES.contains(user.getRole())) {
            throw new RuntimeException("Not an admin account");
        }
        return user;
    }

    // ---- Current user ------------------------------------------------

    // Used by the OAuth2 callback page: the backend redirect after Google
    // login only carries token+refreshToken in the URL (a full-page
    // redirect has no JSON body to read), so the frontend needs a way to
    // fetch the rest of the profile (name, role, company) once it has an
    // access token. Also generally useful as a "refresh my own profile"
    // call. Does NOT issue new tokens — reuses the ones already held.
    public AuthResponse getCurrentUserProfile(User user) {
        AuthResponse resp = new AuthResponse(null, user.getRole().name(), user.getName(), user.getEmail());
        resp.setId(user.getId());
        resp.setEmpId(user.getEmpId());
        resp.setCompanyId(user.getCompany().getId());
        resp.setCompanyName(user.getCompany().getName());
        resp.setCompanySlug(user.getCompany().getSlug());
        resp.setDepartment(user.getDepartment());
        resp.setSalary(user.getSalary());
        resp.setPrimaryOwner(user.isPrimaryOwner());
        resp.setEmailVerified(user.isEmailVerified());
        resp.setPermissions(permissionKeys(user));
        return resp;
    }

    // ---- Token refresh --------------------------------------------------

    public AuthResponse refresh(String rawRefreshToken) {
        var token = tokenService.validateRefreshToken(rawRefreshToken)
                .orElseThrow(() -> new RuntimeException("Refresh token is invalid or has expired. Please sign in again."));
        User user = token.getUser();
        companyGuard.assertActive(user.getCompany().getId());
        if (user.isFrozen()) {
            throw new RuntimeException("ACCOUNT_FROZEN: Your account has been frozen. Contact your administrator.");
        }
        String newRawRefreshToken = tokenService.rotateRefreshToken(token);
        String accessToken = jwtUtil.generateToken(user.getEmail(), user.getRole(), user.getCompany().getId());

        AuthResponse resp = new AuthResponse(accessToken, user.getRole().name(), user.getName(), user.getEmail());
        resp.setRefreshToken(newRawRefreshToken);
        resp.setId(user.getId());
        resp.setEmpId(user.getEmpId());
        resp.setCompanyId(user.getCompany().getId());
        resp.setCompanyName(user.getCompany().getName());
        resp.setCompanySlug(user.getCompany().getSlug());
        resp.setDepartment(user.getDepartment());
        resp.setSalary(user.getSalary());
        resp.setPrimaryOwner(user.isPrimaryOwner());
        resp.setEmailVerified(user.isEmailVerified());
        resp.setPermissions(permissionKeys(user));
        return resp;
    }

    public void logout(String rawRefreshToken) {
        tokenService.validateRefreshToken(rawRefreshToken).ifPresent(tokenService::revokeRefreshToken);
    }

    public void logoutAllDevices(Long userId) {
        tokenService.revokeAllRefreshTokensForUser(userId);
        userRepository.findById(userId).ifPresent(this::revokeAccess);
    }

    /** Signed-in user changes their own password. Other devices are signed out; the one named by keepRawRefreshToken stays. */
    public void changePassword(User user, String currentPassword, String newPassword, String keepRawRefreshToken) {
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Your current password is incorrect.");
        }
        if (currentPassword.equals(newPassword)) {
            throw new IllegalArgumentException("Choose a new password that is different from your current one.");
        }
        String policyError = PasswordPolicy.validate(newPassword);
        if (policyError != null) throw new IllegalArgumentException(policyError);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        tokenService.revokeAllExcept(user.getId(), keepRawRefreshToken);
        revokeAccess(user); // the current browser renews silently with its refresh token
        emailService.sendPasswordChangedEmail(user.getEmail(), user.getName(), user.getCompany().getName());
        auditService.record(user.getCompany().getId(), user.getId(), user.getName(),
                AuditAction.PASSWORD_CHANGED, "USER", String.valueOf(user.getId()), "Password changed from settings");
    }

    // ---- Email verification --------------------------------------------

    @org.springframework.beans.factory.annotation.Value("${app.account-setup.expiration-days:7}")
    private int setupDays;

    /** Onboarding mail for a person an administrator just added: welcome, workspace name, a set-your-password
     *  link (also proves the mailbox) and next steps. No password is ever put in an email. */
    public boolean sendAccountSetupEmail(User user, String addedByName) {
        if (user.getAuthProvider() == User.AuthProvider.GOOGLE) return false;
        String raw = tokenService.issueVerificationToken(user, VerificationToken.Purpose.PASSWORD_RESET, setupDays * 24L * 60L);
        return emailService.sendAccountSetupEmail(user.getEmail(), user.getName(), user.getCompany().getName(),
                user.getCompany().getSlug(), user.getRole().name(), addedByName == null ? "Your administrator" : addedByName, raw);
    }

    public void sendVerificationEmail(User user) {
        if (user.isEmailVerified()) return;
        String rawToken = tokenService.issueVerificationToken(user, VerificationToken.Purpose.EMAIL_VERIFICATION);
        emailService.sendVerificationEmail(user.getEmail(), user.getName(), rawToken);
    }

    /** Silently no-ops for unknown emails and already-verified accounts — deliberately not revealing
     *  which case applies, same reasoning as requestPasswordReset() below. */
    public void resendVerificationEmail(String email, String workspace) {
        accountsFor(email, workspace).forEach(this::sendVerificationEmail);
    }

    /** Accounts matching an email, narrowed to a workspace slug when one is given. */
    private List<User> accountsFor(String email, String workspace) {
        if (email == null) return List.of();
        String ws = workspace == null ? "" : workspace.trim();
        return userRepository.findAllByEmail(email.trim()).stream()
                .filter(u -> ws.isEmpty() || ws.equalsIgnoreCase(u.getCompany().getSlug()))
                .toList();
    }

    public void verifyEmail(String rawToken) {
        VerificationToken token = tokenService.validateVerificationToken(rawToken, VerificationToken.Purpose.EMAIL_VERIFICATION)
                .orElseThrow(() -> new RuntimeException("This verification link is invalid or has expired."));
        User user = token.getUser();
        boolean firstTime = !user.isEmailVerified();
        user.setEmailVerified(true);
        userRepository.save(user);
        tokenService.consumeVerificationToken(token);
        if (firstTime && user.isPrimaryOwner()) {
            emailService.sendOwnerWelcomeEmail(user.getEmail(), user.getName(), user.getCompany().getName(), user.getCompany().getSlug());
        }
    }

    // ---- Password reset --------------------------------------------------

    /** Deliberately does not throw or return any signal distinguishing "no such email" from
     *  "email sent" — telling an attacker which emails are registered is a real enumeration
     *  risk, so the controller always responds with the same generic message regardless. */
    public void requestPasswordReset(String email, String workspace) {
        // Without a workspace every matching account gets its own link (the
        // email names the company), so nothing reveals how many exist.
        for (User user : accountsFor(email, workspace)) {
            if (user.getAuthProvider() == User.AuthProvider.GOOGLE) continue; // nothing to reset
            String rawToken = tokenService.issueVerificationToken(user, VerificationToken.Purpose.PASSWORD_RESET);
            emailService.sendPasswordResetEmail(user.getEmail(), user.getName(), user.getCompany().getName(), rawToken);
        }
    }

    public void resetPassword(String rawToken, String newPassword) {
        String policyError = PasswordPolicy.validate(newPassword);
        if (policyError != null) throw new RuntimeException(policyError);

        VerificationToken token = tokenService.validateVerificationToken(rawToken, VerificationToken.Purpose.PASSWORD_RESET)
                .orElseThrow(() -> new RuntimeException("This reset link is invalid or has expired."));
        User user = token.getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setEmailVerified(true);   // the link only reached the owner of this mailbox
        userRepository.save(user);
        tokenService.consumeVerificationToken(token);
        emailService.sendPasswordChangedEmail(user.getEmail(), user.getName(), user.getCompany().getName());

        // Resetting a password should invalidate every existing session —
        // otherwise a leaked/stolen refresh token would survive the very
        // password change meant to lock the attacker out.
        tokenService.revokeAllRefreshTokensForUser(user.getId());
        revokeAccess(user);
        auditService.record(user.getCompany().getId(), user.getId(), user.getName(),
                AuditAction.PASSWORD_RESET, "USER", String.valueOf(user.getId()), "Password reset via email link");
    }
}
