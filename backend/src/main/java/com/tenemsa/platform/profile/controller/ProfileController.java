package com.tenemsa.platform.profile.controller;

import com.tenemsa.platform.profile.dto.ProfileDtos.*;
import com.tenemsa.platform.profile.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Profiles and the people directory. All endpoints need a signed-in user.
 * Private profile details are only shown to the person, the owner and HR, and birthdays only appear for people who chose to show theirs.
 */
@RestController
@RequestMapping("/api/profile")
@PreAuthorize("isAuthenticated()")
@Tag(name = "Profile")
public class ProfileController {

    private final ProfileService service;

    public ProfileController(ProfileService service) { this.service = service; }

    @Operation(summary = "My profile, including private details and how complete it is")
    @GetMapping("/me")
    public ProfileView me() { return service.me(); }

    @Operation(summary = "Change my own profile. Fields left out stay as they are; an empty string clears a field")
    @PatchMapping("/me")
    public ProfileView updateMe(@RequestBody ProfileUpdate body) { return service.updateMe(body); }

    @Operation(summary = "The people directory: search by name, department, job title, headline or skill")
    @GetMapping("/directory")
    public Directory directory(@RequestParam(required = false) String q, @RequestParam(required = false) String department,
                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "24") int size) {
        return service.directory(q, department, page, size);
    }

    @Operation(summary = "Upcoming birthdays (only for people who chose to show theirs) and work anniversaries")
    @GetMapping("/celebrations")
    public List<Celebration> celebrations(@RequestParam(defaultValue = "30") int days) { return service.celebrations(days); }

    @Operation(summary = "Someone's profile. Private details are included only for the person, the owner and HR")
    @GetMapping("/{userId}")
    public ProfileView get(@PathVariable Long userId) { return service.get(userId); }

    @Operation(summary = "Set work details (job title, employment type, joining date, manager)")
    @PreAuthorize("hasAuthority('user:update')")
    @PutMapping("/{userId}/work")
    public ProfileView updateWork(@PathVariable Long userId, @RequestBody WorkUpdate body) { return service.updateWork(userId, body); }
}
