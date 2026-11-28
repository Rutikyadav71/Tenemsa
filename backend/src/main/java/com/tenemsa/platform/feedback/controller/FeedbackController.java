package com.tenemsa.platform.feedback.controller;

import com.tenemsa.platform.employee.model.User;
import com.tenemsa.platform.employee.repository.UserRepository;
import com.tenemsa.platform.feedback.service.FeedbackService;
import com.tenemsa.platform.security.AuthContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Everyone who is signed in may tell the Tenemsa team what to improve. The team reads it in the platform console. */
@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    private final FeedbackService service;
    private final AuthContext auth;
    private final UserRepository users;

    public FeedbackController(FeedbackService service, AuthContext auth, UserRepository users) {
        this.service = service; this.auth = auth; this.users = users;
    }

    private User me() { return users.findByEmailAndCompanyId(auth.currentEmail(), auth.currentCompanyId()).orElseThrow(); }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody FeedbackService.SubmitRequest req) {
        var f = service.submit(auth.currentCompanyId(), me(), req);
        return ResponseEntity.status(201).body(Map.of("id", f.getId(), "message", "Thank you. Your feedback has reached the Tenemsa team."));
    }

    @GetMapping("/mine")
    public List<Map<String, Object>> mine() {
        return service.mine(auth.currentCompanyId(), me().getEmpId());
    }
}
