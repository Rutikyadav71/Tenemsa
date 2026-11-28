package com.tenemsa.platform.company.service;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.auth.service.AuthService;
import com.tenemsa.platform.auth.model.AuthChallenge;
import com.tenemsa.platform.auth.service.AuthChallengeService;
import com.tenemsa.platform.company.dto.CompanyBrandResponse;
import com.tenemsa.platform.company.dto.CompanyProfileRequest;
import com.tenemsa.platform.company.dto.CompanyProfileResponse;
import com.tenemsa.platform.company.dto.CompanyRegisterRequest;
import com.tenemsa.platform.mail.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import java.util.List;
import java.util.Locale;
import com.tenemsa.platform.company.dto.CompanyResponse;
import com.tenemsa.platform.company.dto.WorkspaceLookupResponse;
import com.tenemsa.platform.company.model.Company;
import com.tenemsa.platform.company.repository.CompanyRepository;
import com.tenemsa.platform.employee.model.Role;
import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.security.PasswordPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Optional;
import java.util.Set;

/**
 * Company lifecycle: self-service registration (company + first Owner in ONE
 * transaction, so a half-created tenant can never exist), workspace lookup for
 * the sign-in flow, and company profile reads/updates.
 */
@Service
public class CompanyService {

    private static final Logger log = LoggerFactory.getLogger(CompanyService.class);

    /** Slugs that would collide with app routes or look official. */
    private static final Set<String> RESERVED_SLUGS = Set.of(
            "admin", "api", "app", "auth", "login", "logout", "register", "workspace", "www",
            "tenemsa", "support", "help", "root", "static", "assets", "oauth", "ws");

    private static final int MAX_NAME = 150;

    @Autowired private CompanyRepository companyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuthService authService;
    @Autowired private AuditService auditService;
    @Autowired private AuthChallengeService challenges;
    @Autowired private EmailService emailService;

    @Value("${app.signup.blocked-email-domains:}") private String blockedEmailDomains;

    /** Thrown for any user-correctable problem; the controller maps it to HTTP 400. */
    public static class RegistrationException extends RuntimeException {
        public RegistrationException(String message) { super(message); }
    }

    /** Creates the company and its Owner. Returns the Owner so the caller can sign them in. */
    @Transactional
    public User register(CompanyRegisterRequest req) {
        String ownerName = clean(req.ownerName());
        validateRegistration(req);
        return createCompany(clean(req.companyName()), ownerName, req.email().trim(), passwordEncoder.encode(req.password()), false);
    }

    /** Every rule a sign-up must meet, shared by the direct path and the emailed-code path. Throws {@link RegistrationException}. */
    public void validateRegistration(CompanyRegisterRequest req) {
        String companyName = clean(req.companyName());
        String ownerName = clean(req.ownerName());
        String email = req.email() == null ? "" : req.email().trim();
        if (companyName.length() < 2) throw new RegistrationException("Company name must be at least 2 characters.");
        if (companyName.length() > MAX_NAME) throw new RegistrationException("Company name is too long.");
        if (ownerName.length() < 2) throw new RegistrationException("Your name must be at least 2 characters.");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw new RegistrationException("Enter a valid email address.");
        if (DisposableEmails.isBlocked(email, blockedEmailDomains)) {
            throw new RegistrationException("Please use your work email address. Temporary mailbox services can't be used to create a workspace.");
        }
        String policyError = PasswordPolicy.validate(req.password());
        if (policyError != null) throw new RegistrationException(policyError);
    }

    /** Step 1 of sign-up when codes are on: check the details, then email a code. Nothing is created yet. */
    public AuthChallengeService.Started startRegistration(CompanyRegisterRequest req, String ip) {
        validateRegistration(req);
        return challenges.beginRegistration(req.email().trim(), clean(req.ownerName()), clean(req.companyName()),
                passwordEncoder.encode(req.password()), ip);
    }

    /** Step 2: the code proved the mailbox, so the company and its Owner are created, already verified. */
    @Transactional(noRollbackFor = com.tenemsa.platform.auth.service.ChallengeException.class)
    public User completeRegistration(String challengeId, String code) {
        AuthChallenge c = challenges.verify(challengeId, code, AuthChallenge.Purpose.REGISTER);
        String[] parts = AuthChallengeService.unpackRegistration(c);
        return createCompany(parts[0], parts[1], c.getEmail(), parts[2], true);
    }

    private User createCompany(String companyName, String ownerName, String email, String passwordHash, boolean emailProven) {
        Company company = companyRepository.save(new Company(companyName, uniqueSlug(companyName)));

        User owner = new User();
        owner.setCompany(company);
        owner.setName(ownerName);
        owner.setEmail(email);
        owner.setPassword(passwordHash);
        owner.setRole(Role.OWNER);
        owner.setPrimaryOwner(true);
        owner.setFrozen(false);
        owner.setEmpId(1); // first user of a brand-new company
        if (emailProven) owner.setEmailVerified(true);
        owner = userRepository.save(owner);
        auditService.record(company.getId(), owner.getId(), owner.getName(), AuditAction.COMPANY_REGISTERED,
                "COMPANY", String.valueOf(company.getId()), "Workspace \"" + company.getName() + "\" created");

        try {
            if (emailProven) emailService.sendOwnerWelcomeEmail(owner.getEmail(), owner.getName(), company.getName(), company.getSlug());
            else authService.sendVerificationEmail(owner);
        } catch (Exception e) {
            // A mail outage must not block creating a workspace; the user can resend from the app.
            log.warn("Could not send the welcome or verification email for new company {}: {}", company.getSlug(), e.getMessage());
        }
        return owner;
    }

    public Optional<WorkspaceLookupResponse> lookup(String slug) {
        if (slug == null || slug.isBlank()) return Optional.empty();
        return companyRepository.findBySlug(slug.trim().toLowerCase())
                .map(c -> new WorkspaceLookupResponse(c.getName(), c.getSlug(), c.getLogoUrl(), c.getBrandColor()));
    }

    /** Type-ahead for "find your workspace": active, publicly listed companies matching the text (at most 8). */
    public List<WorkspaceLookupResponse> search(String text) {
        String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", " ").replaceAll("\\s+", " ").trim();
        if (q.length() < 2 || q.length() > 60) return List.of();
        return companyRepository.searchListed(q, PageRequest.of(0, 8)).stream()
                .map(c -> new WorkspaceLookupResponse(c.getName(), c.getSlug(), c.getLogoUrl(), c.getBrandColor())).toList();
    }

    public CompanyBrandResponse brand(Long companyId) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new RuntimeException("Company not found"));
        return new CompanyBrandResponse(c.getName(), c.getSlug(), c.getLogoUrl(), c.getBrandColor(), c.getTagline());
    }

    public CompanyProfileResponse profile(Long companyId) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new RuntimeException("Company not found"));
        return toProfile(c);
    }

    @Transactional
    public CompanyProfileResponse updateProfile(Long companyId, CompanyProfileRequest r) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new RuntimeException("Company not found"));
        if (r.name() != null) {
            String name = clean(r.name());
            if (name.length() < 2 || name.length() > MAX_NAME) throw new RegistrationException("Company name must be between 2 and " + MAX_NAME + " characters.");
            c.setName(name);
        }
        if (r.brandColor() != null) {
            String color = r.brandColor().trim();
            if (!color.isEmpty() && !color.matches("^#[0-9a-fA-F]{6}$")) throw new RegistrationException("Brand colour must look like #5B5BD6.");
            c.setBrandColor(color.isEmpty() ? null : color.toUpperCase(Locale.ROOT));
        }
        if (r.tagline() != null) c.setTagline(blankToNull(r.tagline()));
        if (r.description() != null) c.setDescription(blankToNull(r.description()));
        if (r.legalName() != null) c.setLegalName(blankToNull(r.legalName()));
        if (r.industry() != null) c.setIndustry(blankToNull(r.industry()));
        if (r.companySize() != null) c.setCompanySize(blankToNull(r.companySize()));
        if (r.foundedYear() != null) {
            int y = r.foundedYear();
            if (y != 0 && (y < 1800 || y > java.time.Year.now().getValue())) throw new RegistrationException("Enter a founding year between 1800 and this year.");
            c.setFoundedYear(y == 0 ? null : y);
        }
        if (r.website() != null) c.setWebsite(webAddress(r.website(), "website"));
        if (r.linkedinUrl() != null) c.setLinkedinUrl(webAddress(r.linkedinUrl(), "LinkedIn"));
        if (r.contactEmail() != null) {
            String e = r.contactEmail().trim();
            if (!e.isEmpty() && !e.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw new RegistrationException("Enter a valid contact email address.");
            c.setContactEmail(e.isEmpty() ? null : e);
        }
        if (r.phone() != null) {
            String p = r.phone().trim();
            if (!p.isEmpty() && !p.matches("^[0-9+()\\-\\s]{5,30}$")) throw new RegistrationException("The phone number may only contain digits, spaces, + ( ) and -.");
            c.setPhone(p.isEmpty() ? null : p);
        }
        if (r.address() != null) c.setAddress(blankToNull(r.address()));
        if (r.city() != null) c.setCity(blankToNull(r.city()));
        if (r.country() != null) c.setCountry(blankToNull(r.country()));
        if (r.timezone() != null) c.setTimezone(blankToNull(r.timezone()));
        if (r.listedPublicly() != null) c.setListedPublicly(r.listedPublicly());
        return toProfile(companyRepository.save(c));
    }

    @Transactional
    public CompanyProfileResponse setLogo(Long companyId, String url) {
        Company c = companyRepository.findById(companyId).orElseThrow(() -> new RuntimeException("Company not found"));
        c.setLogoUrl(url);
        return toProfile(companyRepository.save(c));
    }

    private CompanyProfileResponse toProfile(Company c) {
        return new CompanyProfileResponse(c.getId(), c.getName(), c.getSlug(), c.getLogoUrl(), c.getBrandColor(), c.getTagline(),
                c.getDescription(), c.getLegalName(), c.getIndustry(), c.getCompanySize(), c.getFoundedYear(), c.getWebsite(),
                c.getContactEmail(), c.getPhone(), c.getAddress(), c.getCity(), c.getCountry(), c.getTimezone(), c.getLinkedinUrl(),
                c.isListedPublicly(), c.getCreatedAt(), userRepository.countByCompanyId(c.getId()), c.getPlan());
    }

    private static String blankToNull(String s) {
        String t = clean(s);
        return t.isEmpty() ? null : t;
    }

    /** Only http(s) addresses: a "javascript:" link saved here would run for everyone who clicks it. */
    private static String webAddress(String raw, String what) {
        String t = raw.trim();
        if (t.isEmpty()) return null;
        if (!t.matches("^(?i)https?://[^\\s<>\"']+$")) throw new RegistrationException("The " + what + " address must start with http:// or https://.");
        return t;
    }

    public CompanyResponse get(Long companyId) {
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        return toResponse(c);
    }

    @Transactional
    public CompanyResponse rename(Long companyId, String newName) {
        String name = clean(newName);
        if (name.length() < 2 || name.length() > MAX_NAME) {
            throw new RegistrationException("Company name must be between 2 and " + MAX_NAME + " characters.");
        }
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        c.setName(name); // slug is deliberately immutable: it is the workspace's stable address
        return toResponse(companyRepository.save(c));
    }

    @Transactional
    public CompanyResponse setAiEnabled(Long companyId, boolean enabled) {
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        c.setAiEnabled(enabled);
        return toResponse(companyRepository.save(c));
    }

    private CompanyResponse toResponse(Company c) {
        return new CompanyResponse(c.getId(), c.getName(), c.getSlug(), c.getCreatedAt(),
                userRepository.countByCompanyId(c.getId()), c.isAiEnabled());
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").replaceAll("\\p{Cntrl}", "").trim();
    }

    /** "Acme Corp!" -> "acme-corp"; on collision "acme-corp-2", "acme-corp-3", ... */
    String uniqueSlug(String name) {
        String base = slugify(name);
        String candidate = base;
        int n = 2;
        while (RESERVED_SLUGS.contains(candidate) || companyRepository.existsBySlug(candidate)) {
            candidate = base + "-" + n++;
        }
        return candidate;
    }

    static String slugify(String name) {
        String s = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) s = s.substring(0, 40).replaceAll("-+$", "");
        return s.length() < 3 ? "workspace" : s;
    }
}
