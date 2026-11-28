package com.tenemsa.platform.security.captcha;

/** What the browser sends back to prove a person is there: the picture's id and answer, or a Turnstile token. */
public record CaptchaProof(String id, String answer, String token) {}
