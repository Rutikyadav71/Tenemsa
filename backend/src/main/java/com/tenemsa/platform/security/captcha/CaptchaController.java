package com.tenemsa.platform.security.captcha;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public: hands out a fresh human check (a picture, or the Turnstile site key). */
@RestController
@RequestMapping("/api/auth/captcha")
public class CaptchaController {
    private final CaptchaService captcha;
    public CaptchaController(CaptchaService captcha) { this.captcha = captcha; }

    @GetMapping
    public ResponseEntity<CaptchaService.Challenge> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(captcha.create());
    }
}
