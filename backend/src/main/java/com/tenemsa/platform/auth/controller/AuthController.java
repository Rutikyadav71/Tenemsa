package com.tenemsa.platform.auth.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.auth.dto.AuthResponse;
import com.tenemsa.platform.auth.dto.ChangePasswordRequest;
import com.tenemsa.platform.auth.dto.SessionResponse;
import com.tenemsa.platform.auth.service.TokenService;
import com.tenemsa.platform.auth.dto.ForgotPasswordRequest;
import com.tenemsa.platform.auth.dto.LoginRequest;
import com.tenemsa.platform.auth.dto.RefreshRequest;
import com.tenemsa.platform.auth.dto.ResendVerificationRequest;
import com.tenemsa.platform.auth.dto.ResetPasswordRequest;
import com.tenemsa.platform.auth.dto.VerifyEmailRequest;
import com.tenemsa.platform.auth.dto.TwoFactorRequest;
import com.tenemsa.platform.auth.model.AuthChallenge;
import com.tenemsa.platform.auth.service.AuthChallengeService;
import com.tenemsa.platform.auth.service.ChallengeException;
import com.tenemsa.platform.auth.service.TooManyAttemptsException;
import com.tenemsa.platform.security.ClientIp;
import com.tenemsa.platform.security.captcha.CaptchaService;
import com.tenemsa.platform.auth.service.AuthService;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.security.AuthContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Sign-in and session endpoints: login (with captcha and an optional emailed code step), token refresh, logout, sessions,
 * password change and reset, and email verification. Tokens are issued by AuthService; this class only handles the HTTP side and audit records.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuthContext authContext;
    @Autowired private AuditService auditService;
    @Autowired private TokenService tokenService;
    @Autowired private AuthChallengeService challenges;
    @Autowired private CaptchaService captcha;
    @Autowired private ClientIp clientIp;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String ip = clientIp.of(httpRequest);
        captcha.require(request.getCaptcha(), ip);
        try {
            User user = authService.login(request, ip);
            if (challenges.isEnabled()) {
                // Right password: now prove the mailbox too. No tokens are issued until the code is entered.
                return ResponseEntity.ok(challenges.beginLogin(user, request.isRememberMe(), deviceLabel(httpRequest), ip));
            }
            AuthResponse resp = authService.issueAuthResponse(user, request.isRememberMe(), deviceLabel(httpRequest));
            auditService.record(user.getCompany().getId(), user.getId(), user.getName(),
                    AuditAction.LOGIN_SUCCESS, "USER", String.valueOf(user.getId()), "Signed in with password");
            return ResponseEntity.ok(resp);
        } catch (TooManyAttemptsException e) {
            throw e;
        } catch (RuntimeException e) {
            return errorResponse(e);
        }
    }

    /** Second step of sign-in: the emailed code. Only now are the tokens issued. */
    @PostMapping("/2fa/verify")
    public ResponseEntity<?> verifyTwoFactor(@Valid @RequestBody TwoFactorRequest request, HttpServletRequest httpRequest) {
        AuthChallenge c = challenges.verify(request.getChallengeId(), request.getCode(), AuthChallenge.Purpose.LOGIN);
        User user = userRepository.findByIdAndCompanyId(c.getUserId(), c.getCompanyId())
                .orElseThrow(() -> new ChallengeException("This sign-in has expired. Please start again."));
        try {
            authService.assertCanSignIn(user);
        } catch (RuntimeException e) {
            return errorResponse(e);
        }
        AuthResponse resp = authService.issueAuthResponse(user, c.isRememberMe(), c.getDeviceLabel());
        auditService.record(user.getCompany().getId(), user.getId(), user.getName(),
                AuditAction.LOGIN_SUCCESS, "USER", String.valueOf(user.getId()), "Signed in with password and email code");
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/2fa/resend")
    public ResponseEntity<?> resendTwoFactor(@Valid @RequestBody TwoFactorRequest request) {
        return ResponseEntity.ok(challenges.resend(request.getChallengeId()));
    }

    // Exchanges a valid refresh token for a new access token + rotated
    // refresh token. The frontend calls this transparently (via an axios
    // response interceptor, not user-initiated) whenever a request comes
    // back 401 with an expired access token — see frontend axiosInstance.ts.
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest request) {
        try {
            return ResponseEntity.ok(authService.refresh(request.getRefreshToken()));
        } catch (RuntimeException e) {
            return errorResponse(e);
        }
    }

    // Logs out the current device only — revokes just the refresh token
    // presented, leaving other devices' sessions untouched.
    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody RefreshRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    // Logs out every device — revokes all refresh tokens for the
    // authenticated caller. Requires a valid access token (unlike /logout,
    // which only needs the refresh token itself) since this is a more
    // consequential action tied to "who is asking", not just "which token".
    @PostMapping("/logout-all")
    public ResponseEntity<?> logoutAllDevices() {
        User user = userRepository.findByEmailAndCompanyId(authContext.currentEmail(), authContext.currentCompanyId())
                .orElseThrow(() -> new RuntimeException("Not authenticated"));
        authService.logoutAllDevices(user.getId());
        return ResponseEntity.ok(Map.of("message", "Signed out of all devices"));
    }

    private User caller() {
        return userRepository.findByEmailAndCompanyId(authContext.currentEmail(), authContext.currentCompanyId())
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Not authenticated"));
    }

    // Signed-in password change (different from the emailed reset link): needs the current password.
    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(caller(), request.currentPassword(), request.newPassword(), request.refreshToken());
        return ResponseEntity.ok(Map.of("message", "Password updated. Your other devices were signed out."));
    }

    // The caller's own signed-in devices. The browser sends its own refresh token in X-Refresh-Token so it can be
    // marked "this device"; the token is compared by hash and never echoed back.
    @GetMapping("/sessions")
    public java.util.List<SessionResponse> sessions(@RequestHeader(value = "X-Refresh-Token", required = false) String currentToken) {
        User user = caller();
        String mine = currentToken == null || currentToken.isBlank() ? null : tokenService.hashToken(currentToken);
        return tokenService.activeSessions(user.getId()).stream()
                .map(t -> new SessionResponse(t.getId(), t.getDeviceLabel(), t.getCreatedAt(), t.getExpiresAt(),
                        mine != null && mine.equals(t.getTokenHash()))).toList();
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<?> revokeSession(@PathVariable Long id) {
        User user = caller();
        if (!tokenService.revokeSession(user.getId(), id)) {
            throw new com.tenemsa.platform.common.ResourceNotFoundException("That session doesn't exist.");
        }
        auditService.recordCurrent(AuditAction.SESSION_REVOKED, "USER", String.valueOf(user.getId()), "Signed a device out from settings");
        return ResponseEntity.ok(Map.of("message", "Device signed out."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        captcha.require(request.getCaptcha(), clientIp.of(httpRequest));
        authService.requestPasswordReset(request.getEmail(), request.getWorkspace());
        // Same response regardless of whether the email exists — see
        // AuthService.requestPasswordReset for why.
        return ResponseEntity.ok(Map.of("message", "If an account exists for that email, a reset link has been sent."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest request) {
        try {
            authService.resetPassword(request.getToken(), request.getNewPassword());
            return ResponseEntity.ok(Map.of("message", "Password updated. Please sign in again."));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/verify-email")
    public ResponseEntity<?> verifyEmail(@RequestBody VerifyEmailRequest request) {
        try {
            authService.verifyEmail(request.getToken());
            return ResponseEntity.ok(Map.of("message", "Email verified."));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<?> resendVerification(@Valid @RequestBody ResendVerificationRequest request, HttpServletRequest httpRequest) {
        captcha.require(request.getCaptcha(), clientIp.of(httpRequest));
        authService.resendVerificationEmail(request.getEmail(), request.getWorkspace());
        return ResponseEntity.ok(Map.of("message", "If that account needs verification, a new link has been sent."));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me() {
        User user = userRepository.findByEmailAndCompanyId(authContext.currentEmail(), authContext.currentCompanyId())
                .orElseThrow(() -> new RuntimeException("Not authenticated"));
        return ResponseEntity.ok(authService.getCurrentUserProfile(user));
    }

    @GetMapping("/password-policy")
    public ResponseEntity<?> passwordPolicy() {
        return ResponseEntity.ok(Map.of(
                "minLength", 8,
                "requiresUppercase", true,
                "requiresLowercase", true,
                "requiresDigit", true
        ));
    }

    private ResponseEntity<?> errorResponse(RuntimeException e) {
        String msg = e.getMessage();
        if (msg != null && msg.startsWith("ACCOUNT_FROZEN")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(msg);
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(msg);
    }

    private String deviceLabel(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        return ua != null && ua.length() > 255 ? ua.substring(0, 255) : ua;
    }
}
