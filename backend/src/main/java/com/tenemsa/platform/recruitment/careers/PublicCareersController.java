package com.tenemsa.platform.recruitment.careers;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** Public, unauthenticated, rate limited (see RateLimitFilter). */
@RestController
@RequestMapping("/api/public/careers")
public class PublicCareersController {

    private final PublicCareersService careers;
    public PublicCareersController(PublicCareersService careers) { this.careers = careers; }

    @GetMapping("/{slug}")
    public Map<String, Object> page(@PathVariable String slug) { return careers.page(slug); }

    /** "website" is a hidden field real people never fill in. */
    @PostMapping(value = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> apply(@RequestParam String slug, @RequestParam Long openingId, @RequestParam String name, @RequestParam String email,
                                     @RequestParam(required = false) String phone, @RequestParam(required = false) String cover,
                                     @RequestParam(required = false) String website, @RequestPart(value = "cv", required = false) MultipartFile cv) {
        careers.apply(slug, openingId, name, email, phone, cover, website, cv);
        return Map.of("ok", true);
    }
}
