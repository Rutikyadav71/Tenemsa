package com.tenemsa.platform.company.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.auth.dto.AuthResponse;
import com.tenemsa.platform.auth.service.AuthService;
import com.tenemsa.platform.company.dto.CompanyProfileRequest;
import com.tenemsa.platform.company.dto.CompanyRegisterRequest;
import com.tenemsa.platform.company.dto.RegisterStartRequest;
import com.tenemsa.platform.auth.dto.TwoFactorRequest;
import com.tenemsa.platform.auth.service.AuthChallengeService;
import com.tenemsa.platform.security.ClientIp;
import com.tenemsa.platform.security.captcha.CaptchaService;
import com.tenemsa.platform.upload.service.ProfileImageService;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;
import com.tenemsa.platform.company.dto.CompanyResponse;
import com.tenemsa.platform.company.service.CompanyService;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.security.AuthContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Company (tenant) lifecycle.
 *  - POST /register and GET /lookup are public (a visitor has no account yet).
 *  - /me endpoints always act on the CALLER's company, taken from the JWT —
 *    there is deliberately no /{id} variant, so one tenant can't address another.
 */
@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    @Autowired private CompanyService companyService;
    @Autowired private AuthService authService;
    @Autowired private AuthContext authContext;
    @Autowired private AuditService auditService;
    @Autowired private AuthChallengeService challenges;
    @Autowired private CaptchaService captcha;
    @Autowired private ClientIp clientIp;
    @Autowired private ProfileImageService images;

    private static String deviceOf(HttpServletRequest httpRequest) {
        String ua = httpRequest.getHeader("User-Agent");
        return ua != null && ua.length() > 255 ? ua.substring(0, 255) : ua;
    }

    /**
     * Creates the company and its Owner and signs the Owner in. When emailed codes are on (the default) this is refused,
     * because a company may only be created after the code step: see /register/start and /register/verify.
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterStartRequest req, HttpServletRequest httpRequest) {
        if (challenges.isEnabled()) {
            return ResponseEntity.badRequest().body("Creating a workspace needs an email confirmation step. Please use the sign-up page.");
        }
        captcha.require(req.captcha(), clientIp.of(httpRequest));
        try {
            User owner = companyService.register(req.toCompanyRequest());
            AuthResponse resp = authService.issueAuthResponse(owner, false, deviceOf(httpRequest));
            return ResponseEntity.status(HttpStatus.CREATED).body(resp);
        } catch (CompanyService.RegistrationException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /** Step 1 of sign-up: check the details and the human check, then email a code. Nothing is created yet. */
    @PostMapping("/register/start")
    public ResponseEntity<?> registerStart(@Valid @RequestBody RegisterStartRequest req, HttpServletRequest httpRequest) {
        String ip = clientIp.of(httpRequest);
        // A real person never sees this field. A script that fills every input gets the same answer as a wrong code, with no detail.
        if (req.website() != null && !req.website().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "We couldn't start your sign-up. Please try again."));
        }
        captcha.require(req.captcha(), ip);
        try {
            return ResponseEntity.ok(companyService.startRegistration(req.toCompanyRequest(), ip));
        } catch (CompanyService.RegistrationException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** Step 2 of sign-up: the code from the email creates the company and signs the Owner in. */
    @PostMapping("/register/verify")
    public ResponseEntity<?> registerVerify(@Valid @RequestBody TwoFactorRequest req, HttpServletRequest httpRequest) {
        User owner = companyService.completeRegistration(req.getChallengeId(), req.getCode());
        AuthResponse resp = authService.issueAuthResponse(owner, false, deviceOf(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    @PostMapping("/register/resend")
    public ResponseEntity<?> registerResend(@Valid @RequestBody TwoFactorRequest req) {
        return ResponseEntity.ok(challenges.resend(req.getChallengeId()));
    }

    /** Type-ahead for "find your workspace": publicly listed companies whose name or address matches. */
    @GetMapping("/search")
    public ResponseEntity<?> search(@RequestParam("q") String q) {
        return ResponseEntity.ok(companyService.search(q));
    }

    /** Name, logo and colour of the caller's company, for every screen that shows the brand. */
    @GetMapping("/brand")
    public ResponseEntity<?> brand() {
        return ResponseEntity.ok(companyService.brand(authContext.currentCompanyId()));
    }

    @GetMapping("/me/profile")
    public ResponseEntity<?> profile() {
        return ResponseEntity.ok(companyService.profile(authContext.currentCompanyId()));
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/me/profile")
    public ResponseEntity<?> updateProfile(@Valid @RequestBody CompanyProfileRequest req) {
        try {
            var updated = companyService.updateProfile(authContext.currentCompanyId(), req);
            auditService.recordCurrent(AuditAction.COMPANY_PROFILE_UPDATED, "COMPANY", String.valueOf(updated.id()), "Updated the company profile");
            return ResponseEntity.ok(updated);
        } catch (CompanyService.RegistrationException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PostMapping(value = "/me/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadLogo(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) return ResponseEntity.badRequest().body(Map.of("message", "No file provided."));
        Long companyId = authContext.currentCompanyId();
        try {
            String url = images.store(file, companyId, "company:" + companyId, "company_" + companyId);
            var updated = companyService.setLogo(companyId, url);
            auditService.recordCurrent(AuditAction.COMPANY_LOGO_CHANGED, "COMPANY", String.valueOf(updated.id()), "Changed the company logo");
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (java.io.IOException e) {
            return ResponseEntity.internalServerError().body(Map.of("message", "We couldn't save the logo. Please try again."));
        }
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @DeleteMapping("/me/logo")
    public ResponseEntity<?> removeLogo() {
        var updated = companyService.setLogo(authContext.currentCompanyId(), null);
        auditService.recordCurrent(AuditAction.COMPANY_LOGO_CHANGED, "COMPANY", String.valueOf(updated.id()), "Removed the company logo");
        return ResponseEntity.ok(updated);
    }

    /** "Find your workspace": returns just the display name for a slug. */
    @GetMapping("/lookup")
    public ResponseEntity<?> lookup(@RequestParam String slug) {
        return companyService.lookup(slug)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("message", "We couldn't find that workspace.")));
    }

    @GetMapping("/me")
    public CompanyResponse me() {
        return companyService.get(authContext.currentCompanyId());
    }

    /** Company-wide AI switch. Nothing is deleted when it is off; AI features simply refuse to run. */
    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/me/ai")
    public ResponseEntity<?> setAi(@RequestBody Map<String, Boolean> body) {
        Boolean enabled = body.get("enabled");
        if (enabled == null) return ResponseEntity.badRequest().body("Field \"enabled\" is required.");
        var updated = companyService.setAiEnabled(authContext.currentCompanyId(), enabled);
        auditService.recordCurrent(AuditAction.COMPANY_AI_TOGGLED, "COMPANY", String.valueOf(updated.id()),
                enabled ? "Turned AI features on" : "Turned AI features off");
        return ResponseEntity.ok(updated);
    }

    @PreAuthorize("hasAuthority('company:manage')")
    @PutMapping("/me")
    public ResponseEntity<?> rename(@RequestBody Map<String, String> body) {
        try {
            var updated = companyService.rename(authContext.currentCompanyId(), body.get("name"));
            auditService.recordCurrent(AuditAction.COMPANY_RENAMED, "COMPANY", String.valueOf(updated.id()),
                    "Renamed company to \"" + updated.name() + "\"");
            return ResponseEntity.ok(updated);
        } catch (CompanyService.RegistrationException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
