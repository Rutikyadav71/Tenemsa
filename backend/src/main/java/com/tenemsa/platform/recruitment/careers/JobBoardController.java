package com.tenemsa.platform.recruitment.careers;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Public, unauthenticated and rate limited (see RateLimitFilter). Applying uses the same endpoint as a company's own careers page. */
@RestController
@RequestMapping("/api/public/jobs")
public class JobBoardController {

    private final JobBoardService board; private final JobAlertService alerts;
    public JobBoardController(JobBoardService board, JobAlertService alerts) { this.board = board; this.alerts = alerts; }

    @GetMapping
    public Map<String, Object> search(@RequestParam(required = false) String q, @RequestParam(required = false) String location,
                                      @RequestParam(required = false) String type, @RequestParam(required = false) String workMode,
                                      @RequestParam(required = false) String department, @RequestParam(required = false) String company,
                                      @RequestParam(required = false) String posted, @RequestParam(required = false) String sort,
                                      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return board.search(q, location, type, workMode, department, company, posted, sort, page, size);
    }

    /** Saved jobs live in the visitor's browser; this returns the ones that are still open (up to 30). */
    @GetMapping("/batch")
    public List<Map<String, Object>> batch(@RequestParam List<Long> ids) { return board.batch(ids); }

    public record AlertRequest(String email, String keywords, String location, String workMode, String type, String department, String company, String frequency, String website) {}
    public record TokenRequest(String token) {}

    @PostMapping("/alerts")
    public Map<String, Object> subscribe(@RequestBody AlertRequest r) {
        alerts.subscribe(r.email(), new JobAlertService.Search(r.keywords(), r.location(), r.workMode(), r.type(), r.department(), r.company()), r.frequency(), r.website());
        return Map.of("ok", true);
    }

    @PostMapping("/alerts/confirm")
    public Map<String, Object> confirm(@RequestBody TokenRequest r) { return Map.of("ok", alerts.confirm(r.token())); }

    @PostMapping("/alerts/unsubscribe")
    public Map<String, Object> unsubscribe(@RequestBody TokenRequest r) { return Map.of("ok", alerts.unsubscribe(r.token())); }

    @GetMapping("/facets")
    public Map<String, Object> facets() { return board.facets(); }

    @GetMapping("/{id}")
    public Map<String, Object> one(@PathVariable Long id) { return board.detail(id); }
}
