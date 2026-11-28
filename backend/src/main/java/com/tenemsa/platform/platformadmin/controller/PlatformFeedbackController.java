package com.tenemsa.platform.platformadmin.controller;

import com.tenemsa.platform.platformadmin.security.PlatformJwtFilter;
import com.tenemsa.platform.platformadmin.service.PlatformException;
import com.tenemsa.platform.platformadmin.service.PlatformFeedbackService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Feedback inbox for the Tenemsa team. Exists only when the console is switched on. */
@RestController
@RequestMapping("/api/platform/feedback")
@ConditionalOnProperty(name = "platform.enabled", havingValue = "true")
public class PlatformFeedbackController {

    private final PlatformFeedbackService service;

    public PlatformFeedbackController(PlatformFeedbackService service) { this.service = service; }

    private static PlatformJwtFilter.Principal me() {
        return (PlatformJwtFilter.Principal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String status, @RequestParam(required = false) String category,
                                    @RequestParam(required = false) String area, @RequestParam(required = false) Integer rating,
                                    @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "15") int size) {
        return service.list(status, category, area, rating, q, page, size);
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() { return service.summary(); }

    @GetMapping("/wishes")
    public List<Map<String, Object>> wishes() { return service.wishes(); }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id, @RequestBody PlatformFeedbackService.UpdateRequest r, HttpServletRequest req) {
        return service.update(id, r, me().id(), me().email(), req.getRemoteAddr());
    }

    @ExceptionHandler(PlatformException.class)
    public ResponseEntity<?> handle(PlatformException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
