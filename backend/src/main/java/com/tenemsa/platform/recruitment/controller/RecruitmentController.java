package com.tenemsa.platform.recruitment.controller;

import com.tenemsa.platform.audit.model.AuditAction;
import com.tenemsa.platform.audit.service.AuditService;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.recruitment.model.Candidate;
import com.tenemsa.platform.recruitment.model.JobOpening;
import com.tenemsa.platform.recruitment.service.CvService;
import com.tenemsa.platform.recruitment.service.RecruitmentService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Recruitment is for admins and HR; candidates are private to them. */
@RestController
@RequestMapping("/api/recruitment")
@PreAuthorize("hasAnyAuthority('company:manage','user:update')")
public class RecruitmentController {

    private final RecruitmentService svc; private final CvService cvs; private final com.tenemsa.platform.company.repository.CompanyRepository companies; private final AuthContext auth; private final UserRepository users; private final AuditService audit; private final com.tenemsa.platform.invitation.service.InvitationService invitations;

    public RecruitmentController(RecruitmentService svc, CvService cvs, com.tenemsa.platform.company.repository.CompanyRepository companies, AuthContext auth, UserRepository users, AuditService audit, com.tenemsa.platform.invitation.service.InvitationService invitations) { this.invitations = invitations; this.svc = svc; this.cvs = cvs; this.companies = companies; this.auth = auth; this.users = users; this.audit = audit; }

    private Long company() { return auth.currentCompanyId(); }
    private int me() {
        Integer id = users.findByEmailAndCompanyId(auth.currentEmail(), company()).map(u -> u.getEmpId()).orElse(null);
        if (id == null) throw new IllegalArgumentException("Your account has no employee ID.");
        return id;
    }
    private void log(String type, Object id, String text) { audit.recordCurrent(AuditAction.RECRUITMENT_CHANGED, type, String.valueOf(id), text); }

    @GetMapping("/summary")
    public Map<String, Object> summary() { return svc.summary(company()); }

    @GetMapping("/openings")
    public List<Map<String, Object>> openings(@RequestParam(required = false) String status) { return svc.listOpenings(company(), status); }

    @PostMapping("/openings")
    public ResponseEntity<?> createOpening(@RequestBody RecruitmentService.OpeningInput in) {
        JobOpening o = svc.createOpening(company(), me(), in); log("OPENING", o.getId(), "Created the opening " + o.getTitle());
        return ResponseEntity.status(201).body(Map.of("id", o.getId()));
    }

    @PutMapping("/openings/{id}")
    public Map<String, Object> updateOpening(@PathVariable Long id, @RequestBody RecruitmentService.OpeningInput in) {
        JobOpening o = svc.updateOpening(company(), id, in); log("OPENING", id, "Changed the opening " + o.getTitle() + " (" + o.getStatus() + ")");
        return Map.of("id", o.getId());
    }

    @DeleteMapping("/openings/{id}")
    public Map<String, Object> deleteOpening(@PathVariable Long id) { svc.deleteOpening(company(), id); log("OPENING", id, "Deleted an opening and its candidates"); return Map.of("ok", true); }

    @GetMapping("/openings/{id}/candidates")
    public List<Map<String, Object>> candidates(@PathVariable Long id, @RequestParam(required = false) String stage, @RequestParam(required = false) String q) { return svc.listCandidates(company(), id, stage, q); }

    @PostMapping("/candidates")
    public ResponseEntity<?> addCandidate(@RequestBody RecruitmentService.CandidateInput in) {
        Candidate c = svc.addCandidate(company(), in); log("CANDIDATE", c.getId(), "Added a candidate to opening " + c.getOpeningId());
        return ResponseEntity.status(201).body(Map.of("id", c.getId()));
    }

    @GetMapping("/candidates/{id}")
    public Map<String, Object> candidate(@PathVariable Long id) { return svc.candidateDetail(company(), id); }

    public record StageRequest(String stage, String reason) {}
    @PostMapping("/candidates/{id}/stage")
    public Map<String, Object> stage(@PathVariable Long id, @RequestBody StageRequest r) {
        Candidate c = svc.moveStage(company(), id, r.stage(), r.reason()); log("CANDIDATE", id, "Moved a candidate to " + c.getStage());
        return svc.candidateDetail(company(), id);
    }

    public record JoinRequest(com.tenemsa.platform.employee.model.Role role) {}

    /** Turns a hired candidate into an invitation to join the company (same rules, limits and email as Invitations). Their CV and notes stay on the candidate record. */
    @PostMapping("/candidates/{id}/invite")
    public Map<String, Object> inviteHired(@PathVariable Long id, @RequestBody JoinRequest r) {
        RecruitmentService.HireInfo h = svc.hireInfo(company(), id);
        if (r == null || r.role() == null) throw new IllegalArgumentException("Choose a role for the new employee.");
        var res = invitations.invite(company(), users.findByEmailAndCompanyId(auth.currentEmail(), company()).orElseThrow(() -> new IllegalArgumentException("Your account was not found.")), new com.tenemsa.platform.invitation.dto.InvitationRequest(h.email(), h.name(), r.role(), h.department()));
        log("CANDIDATE", id, "Invited the hired candidate to join as " + r.role());
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("email", h.email()); m.put("emailSent", res.emailSent());
        return m;
    }

    public record NoteRequest(String kind, Integer score, String body) {}
    @PostMapping("/candidates/{id}/notes")
    public ResponseEntity<?> note(@PathVariable Long id, @RequestBody NoteRequest r) { svc.addNote(company(), id, me(), r.kind(), r.score(), r.body()); return ResponseEntity.status(201).body(svc.candidateDetail(company(), id)); }

    @GetMapping("/listing")
    public Map<String, Object> listing() { return listingView(); }

    public record ListingRequest(boolean listed) {}

    /** Choose whether this company's Open jobs also appear on the global Tenemsa Jobs board. */
    @PutMapping("/listing")
    public Map<String, Object> setListing(@RequestBody ListingRequest r) {
        var c = companies.findById(company()).orElseThrow();
        c.setJobsListed(r.listed()); companies.save(c);
        log("COMPANY", company(), r.listed() ? "Listed our jobs on the Tenemsa Jobs board" : "Removed our jobs from the Tenemsa Jobs board");
        return listingView();
    }

    private Map<String, Object> listingView() {
        var c = companies.findById(company()).orElseThrow();
        return Map.of("listed", c.isJobsListed(), "slug", c.getSlug());
    }

    @PostMapping(value = "/candidates/{id}/cv", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadCv(@PathVariable Long id, @RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
        cvs.store(company(), id, cvs.check(file)); log("CANDIDATE", id, "Attached a CV to a candidate");
        return svc.candidateDetail(company(), id);
    }

    @GetMapping("/candidates/{id}/cv")
    public ResponseEntity<byte[]> downloadCv(@PathVariable Long id) {
        CvService.Download d = cvs.download(company(), id);
        return ResponseEntity.ok().contentType(org.springframework.http.MediaType.parseMediaType(d.contentType()))
                .header("Content-Disposition", org.springframework.http.ContentDisposition.attachment().filename(d.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(d.bytes());
    }

    @DeleteMapping("/candidates/{id}/cv")
    public Map<String, Object> deleteCv(@PathVariable Long id) { cvs.purge(company(), id); log("CANDIDATE", id, "Removed a candidate's CV"); return svc.candidateDetail(company(), id); }

    @DeleteMapping("/candidates/{id}")
    public Map<String, Object> deleteCandidate(@PathVariable Long id) { svc.deleteCandidate(company(), id); log("CANDIDATE", id, "Deleted a candidate and their notes"); return Map.of("ok", true); }
}
